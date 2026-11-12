package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.McfConfigDTO.McfConfigResponseDTO;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfFrame;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfFrame.McfProtocolException;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfFrame.ParsedResponse;
import com.fazecast.jSerialComm.SerialPort;
import com.fazecast.jSerialComm.SerialPortDataListener;
import com.fazecast.jSerialComm.SerialPortEvent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service de communication bas niveau avec le MCF.
 *
 * <p><b>Concurrence</b> : un bus série ne peut traiter qu'une transaction à la fois.
 * Toute la séquence {@code ensurePortIsOpen → write → read → retry} est protégée
 * par un verrou unique ({@link #busLock}) pour empêcher les collisions entre
 * threads (keep-alive, endpoints HTTP, scheduler quotidien, etc.).</p>
 *
 * <p><b>Reconnexion automatique</b> : le port est invalidé dès qu'une déconnexion
 * physique est détectée (listener jSerialComm ou absence du device dans
 * {@code getCommPorts()}), et rouvert automatiquement au prochain appel.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class McfCommunicationV1Service {

    private final McfConfigV1Service mcfConfigService;

    private volatile SerialPort serialPort;
    private volatile McfConfigResponseDTO currentConfig;

    /**
     * Verrou unique protégeant TOUT le cycle de vie du bus :
     * ouverture/fermeture du port ET transactions write/read.
     * Garantit qu'une seule trame circule à la fois.
     */
    private final Object busLock = new Object();

    /**
     * Exécute une séquence de commandes (ex. certification C0h → 38h) sans qu'aucune
     * autre commande, notamment un C1h de supervision, ne s'intercale sur le bus.
     * Le verrou étant réentrant, les {@code sendCommand} internes restent valides.
     */
    public <T> T withBusLock(java.util.concurrent.Callable<T> sequence) throws Exception {
        synchronized (busLock) {
            return sequence.call();
        }
    }

    /** Flag d'invalidation — évite le flood de logs et les races listener/appelant. */
    private final AtomicBoolean portInvalidated = new AtomicBoolean(false);

    /** Compteur SEQ thread-safe (0x30 → 0xFF). */
    private int seqCounter = 0x30;

    // ─── Timeouts ───
    private static final long RESPONSE_MAX_WAIT_MS = 30000;
    private static final long FIRST_BYTE_WAIT_MS   = 300;
    private static final long FRAME_FILL_WAIT_MS   = 500;
    private static final long TX_SETTLE_MS         = 100;
    private static final long NAK_RETRY_DELAY_MS   = 150;
    /** Délai laissé au firmware MCF pour se stabiliser après (re)branchement USB. */
    private static final long POST_OPEN_WARMUP_MS  = 500;
    /** Délai minimal entre deux commandes consécutives (laisse le MCF respirer). */
    private static final long INTER_COMMAND_MS     = 100;

    /** Timestamp de la dernière commande émise (pour espacer les trames). */
    private long lastCommandEndTime = 0L;

    @PostConstruct
    public void init() {
        log.info("Service de communication MCF prêt (protocole SECeF v1.1).");
    }

    // ═══════════════════════════════════════════════════════════════════════
    // GESTION DU PORT SÉRIE — avec détection de disparition physique
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * ⚠️ DOIT être appelé en tenant {@link #busLock}.
     */
    private void ensurePortIsOpen() {
        // ─── 1. Vérifier que le port en cache est toujours valide ───
        if (serialPort != null) {
            boolean stillPresent = isPortStillPresent(serialPort);
            if (portInvalidated.get() || !serialPort.isOpen() || !stillPresent) {
                log.warn("Port {} invalide (invalidated={}, isOpen={}, present={}) → fermeture.",
                        safePortName(serialPort),
                        portInvalidated.get(),
                        serialPort.isOpen(),
                        stillPresent);
                closeQuietly();
                portInvalidated.set(false);
            } else {
                return;
            }
        }

        // ─── 2. Ouvrir un nouveau port ───
        McfConfigResponseDTO config = mcfConfigService.getCurrentUserConfigOrFirstLine();
        if (config == null) throw new IllegalStateException("Aucune config MCF disponible.");
        currentConfig = config;

        String resolvedPortName = resolvePortName(config.getSerialPortName());

        SerialPort newPort = SerialPort.getCommPort(resolvedPortName);
        newPort.setBaudRate(config.getSerialBaudRate() != null ? config.getSerialBaudRate() : 115200);
        newPort.setNumDataBits(8);
        newPort.setNumStopBits(1);
        newPort.setParity(SerialPort.NO_PARITY);
        newPort.setComPortTimeouts(SerialPort.TIMEOUT_READ_BLOCKING, 1000, 0);

        if (!newPort.openPort()) {
            throw new IllegalStateException("Impossible d'ouvrir " + resolvedPortName);
        }

        // ─── 3. Warm-up : laisser le firmware se stabiliser ───
        try {
            Thread.sleep(POST_OPEN_WARMUP_MS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }

        // ─── 4. Purger les octets parasites éventuels ───
        try {
            int garbage = newPort.bytesAvailable();
            if (garbage > 0) {
                byte[] trash = new byte[garbage];
                newPort.readBytes(trash, garbage);
                log.debug("🧹 {} octet(s) résiduel(s) purgé(s) après ouverture", garbage);
            }
        } catch (Exception e) {
            log.debug("Purge buffer post-ouverture échouée : {}", e.getMessage());
        }

        // ─── 5. Écouter la déconnexion physique (avec guard anti-flood) ───
        newPort.addDataListener(new SerialPortDataListener() {
            @Override
            public int getListeningEvents() {
                return SerialPort.LISTENING_EVENT_PORT_DISCONNECTED;
            }

            @Override
            public void serialEvent(SerialPortEvent event) {
                if (event.getEventType() == SerialPort.LISTENING_EVENT_PORT_DISCONNECTED) {
                    if (portInvalidated.compareAndSet(false, true)) {
                        log.warn("🔌 Déconnexion physique détectée sur {} — invalidation du port.",
                                resolvedPortName);
                    }
                }
            }
        });

        serialPort = newPort;
        lastCommandEndTime = 0L;   // reset délai inter-commandes
        log.info("✅ Port {} ouvert ({} 8N1)", resolvedPortName, newPort.getBaudRate());
    }

    private boolean isPortStillPresent(SerialPort port) {
        try {
            String name = port.getSystemPortName();
            return Arrays.stream(SerialPort.getCommPorts())
                    .anyMatch(p -> p.getSystemPortName().equals(name));
        } catch (Exception e) {
            return false;
        }
    }

    private String resolvePortName(String configuredName) {
        SerialPort[] available = SerialPort.getCommPorts();
        if (available.length == 0) {
            throw new IllegalStateException("Aucun port série détecté. MCF débranché ?");
        }

        Optional<SerialPort> exact = Arrays.stream(available)
                .filter(p -> p.getSystemPortName().equals(configuredName))
                .findFirst();
        if (exact.isPresent()) return exact.get().getSystemPortName();

        String firstAvailable = available[0].getSystemPortName();
        log.warn("⚠️ Port configuré '{}' introuvable. Basculement sur '{}'. Ports disponibles : {}",
                configuredName,
                firstAvailable,
                Arrays.stream(available).map(SerialPort::getSystemPortName).toList());
        return firstAvailable;
    }

    private String safePortName(SerialPort port) {
        try { return port.getSystemPortName(); } catch (Exception e) { return "?"; }
    }

    private void closeQuietly() {
        if (serialPort != null) {
            try {
                if (serialPort.isOpen()) serialPort.closePort();
            } catch (Exception e) {
                log.debug("Erreur fermeture port : {}", e.getMessage());
            } finally {
                serialPort = null;
            }
        }
    }

    /**
     * ⚠️ DOIT être appelé en tenant {@link #busLock}.
     */
    private void invalidatePort(String reason) {
        log.warn("Invalidation du port ({}). Il sera rouvert au prochain appel.", reason);
        closeQuietly();
        portInvalidated.set(false);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ENVOI D'UNE COMMANDE — SÉRIALISÉ VIA busLock
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Envoie une commande au MCF et retourne la réponse parsée.
     *
     * <p><b>Thread-safe</b> : toute la séquence (ouverture port, écriture,
     * lecture, retry) est protégée par {@link #busLock}. Deux threads ne
     * peuvent JAMAIS écrire en même temps sur le bus.</p>
     */
    public ParsedResponse sendCommand(byte cmd, String data) throws Exception {
        synchronized (busLock) {
            // ─── Espacement inter-commandes (laisse le MCF respirer) ───
            applyInterCommandDelay();

            ensurePortIsOpen();

            int seq = getNextSeq();
            byte[] txFrame = McfFrame.buildCommand(seq, cmd, data);

            int maxRetries = 3;
            for (int attempt = 1; attempt <= maxRetries; attempt++) {
                try {
                    log.info("📤 [SEQ=0x{}] CMD=0x{} DATA='{}'",
                            String.format("%02X", seq),
                            String.format("%02X", cmd),
                            truncate(data, 60));
                    log.debug("   TX HEX: {}", bytesToHex(txFrame, txFrame.length));

                    if (serialPort == null || !serialPort.isOpen()) {
                        throw new McfProtocolException("Port fermé avant écriture");
                    }
                    serialPort.writeBytes(txFrame, txFrame.length);
                    Thread.sleep(TX_SETTLE_MS);

                    ParsedResponse response = readResponse();

                    if (response.isNak()) {
                        log.warn("   ⚠️ NAK seul (tentative {}/{}). Renvoi...", attempt, maxRetries);
                        Thread.sleep(NAK_RETRY_DELAY_MS);
                        continue;
                    }

                    log.info("✅ [SEQ=0x{}] CMD=0x{} → DATA='{}'",
                            String.format("%02X", response.getSeq()),
                            String.format("%02X", response.getCmd()),
                            truncate(response.getData(), 100));
                    log.info("   STA = 0x{} → {}",
                            String.format("%012X", response.getSta()),
                            response.decodeSta());

                    lastCommandEndTime = System.currentTimeMillis();
                    return response;

                } catch (McfProtocolException e) {
                    log.warn("   ⚠️ Erreur lecture (tentative {}/{}) : {}",
                            attempt, maxRetries, e.getMessage());
                    invalidatePort("erreur lecture : " + e.getMessage());
                    ensurePortIsOpen();
                    if (attempt < maxRetries) {
                        Thread.sleep(NAK_RETRY_DELAY_MS);
                        continue;
                    }
                    throw e;

                } catch (Exception e) {
                    log.warn("   ⚠️ Erreur I/O (tentative {}/{}) : {}",
                            attempt, maxRetries, e.getMessage());
                    invalidatePort("erreur I/O : " + e.getMessage());
                    ensurePortIsOpen();
                    if (attempt < maxRetries) {
                        Thread.sleep(NAK_RETRY_DELAY_MS);
                        continue;
                    }
                    throw e;
                }
            }
            throw new McfProtocolException("Échec après " + maxRetries + " tentatives pour CMD=0x"
                    + String.format("%02X", cmd));
        }
    }

    /**
     * Respecte un délai minimal entre deux commandes consécutives.
     * ⚠️ DOIT être appelé en tenant {@link #busLock}.
     */
    private void applyInterCommandDelay() {
        if (lastCommandEndTime == 0L) return;
        long elapsed = System.currentTimeMillis() - lastCommandEndTime;
        long remaining = INTER_COMMAND_MS - elapsed;
        if (remaining > 0) {
            try {
                Thread.sleep(remaining);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LECTURE D'UNE RÉPONSE
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * ⚠️ DOIT être appelé en tenant {@link #busLock}.
     */
    private ParsedResponse readResponse() throws Exception {
        long start = System.currentTimeMillis();

        // ─── Attendre le premier octet ───
        while (true) {
            if (serialPort == null || !serialPort.isOpen()) {
                throw new McfProtocolException("Port fermé pendant la lecture");
            }
            int avail = serialPort.bytesAvailable();
            if (avail > 0) break;
            if (System.currentTimeMillis() - start > RESPONSE_MAX_WAIT_MS) {
                throw new McfProtocolException(
                        "Timeout : aucun octet reçu après " + RESPONSE_MAX_WAIT_MS + "ms");
            }
            Thread.sleep(10);
        }

        Thread.sleep(FIRST_BYTE_WAIT_MS);

        byte[] accumulated = new byte[512];
        int totalRead = 0;
        long lastDataTime = System.currentTimeMillis();

        while (System.currentTimeMillis() - lastDataTime < FRAME_FILL_WAIT_MS) {
            if (serialPort == null || !serialPort.isOpen()) {
                throw new McfProtocolException("Port fermé pendant la lecture");
            }
            int avail = serialPort.bytesAvailable();
            if (avail > 0) {
                byte[] chunk = new byte[Math.min(avail, accumulated.length - totalRead)];
                int read = serialPort.readBytes(chunk, chunk.length);
                if (read > 0) {
                    System.arraycopy(chunk, 0, accumulated, totalRead, read);
                    totalRead += read;
                    lastDataTime = System.currentTimeMillis();
                    if (accumulated[totalRead - 1] == McfFrame.ETX) break;
                }
            } else {
                Thread.sleep(20);
            }
        }

        if (totalRead == 0) throw new McfProtocolException("Aucun octet lu");

        byte[] response = new byte[totalRead];
        System.arraycopy(accumulated, 0, response, 0, totalRead);

        log.debug("📥 Trame reçue ({} octets) : {}", totalRead, bytesToHex(response, totalRead));
        return McfFrame.parseResponse(response);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * ⚠️ DOIT être appelé en tenant {@link #busLock} (via sendCommand).
     */
    private int getNextSeq() {
        if (seqCounter > 0xFF) seqCounter = 0x30;
        return seqCounter++;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private String bytesToHex(byte[] bytes, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(String.format("%02X ", bytes[i]));
        }
        return sb.toString().trim();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // COMMANDES PUBLIQUES
    // ═══════════════════════════════════════════════════════════════════════

    public ParsedResponse etatMcf()                     throws Exception { return sendCommand((byte) 0xC1, ""); }
    public ParsedResponse etatConnexion()               throws Exception { return sendCommand((byte) 0xC2, ""); }
    public ParsedResponse infoContribuable(String o)    throws Exception { return sendCommand((byte) 0x2B, o); }
    public ParsedResponse infoClient(String d)          throws Exception { return sendCommand((byte) 0xC3, d); }
    public ParsedResponse debutFacture(String d)        throws Exception { return sendCommand((byte) 0xC0, d); }
    public ParsedResponse ajouterArticle(String d)      throws Exception { return sendCommand((byte) 0x31, d); }
    public ParsedResponse sousTotal()                   throws Exception { return sendCommand((byte) 0x33, ""); }
    public ParsedResponse paiements(String d)           throws Exception { return sendCommand((byte) 0x35, d); }
    public ParsedResponse infoSupplementaires(String d) throws Exception { return sendCommand((byte) 0x36, d); }
    public ParsedResponse finFacture(String d)          throws Exception { return sendCommand((byte) 0x38, d); }

    public boolean isMcfConnected() {
        try {
            ParsedResponse r = etatMcf();
            return r != null && r.isOk();
        } catch (Exception e) {
            log.warn("MCF non joignable : {}", e.getMessage());
            return false;
        }
    }

    @PreDestroy
    public void close() {
        synchronized (busLock) {
            closeQuietly();
            log.info("Port MCF fermé.");
        }
    }
}