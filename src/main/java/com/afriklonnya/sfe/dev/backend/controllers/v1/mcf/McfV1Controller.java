package com.afriklonnya.sfe.dev.backend.controllers.v1.mcf;

import com.afriklonnya.sfe.dev.backend.services.v1.McfCommunicationV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfFrame.ParsedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/v1/sfe/mcf")
@RequiredArgsConstructor
@Tag(name = "Certification & Rapports SFE-MCF",
     description = "API d'interaction MCF conforme au protocole SECeF BF ST 1.1")
public class McfV1Controller {

    private static final Logger log = LoggerFactory.getLogger(McfV1Controller.class);

    /**
     * Intervalle de ping en fonctionnement nominal (MCF joignable).
     * Compromis : assez fréquent pour détecter une panne en < 1 min,
     * assez rare pour ne pas saturer le bus série.
     */
    private static final long NORMAL_PING_INTERVAL_MS = 30_000L;

    /**
     * Intervalle de ping en mode reconnexion (MCF injoignable).
     * Réduit à 5 s pour reprendre la main rapidement après rebranchement.
     */
    private static final long RECONNECT_PING_INTERVAL_MS = 5_000L;

    /**
     * Période du scheduler. Doit être ≤ au plus petit intervalle de ping
     * (RECONNECT_PING_INTERVAL_MS) pour que le mode reconnexion soit effectif.
     */
    private static final long SCHEDULER_TICK_MS = 5_000L;

    /**
     * Ancienneté maximale du cache d'état avant de forcer une nouvelle
     * interrogation réelle du MCF (cas où le keep-alive serait bloqué).
     */
    private static final long STATE_CACHE_MAX_AGE_MS = 60_000L;

    private final McfCommunicationV1Service mcfService;

    private volatile boolean systemAlertActive = true;

    /** Vrai si le MCF est actuellement injoignable (mode reconnexion rapide). */
    private volatile boolean reconnecting = false;

    /** Timestamp du dernier ping émis (pour espacer les pings en mode nominal). */
    private volatile long lastPingTime = 0L;

    // ═══════════════════════════════════════════════════════════════════════
    // CACHE D'ÉTAT MCF — évite de saturer le bus série via /status
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Dernier état connu du MCF, mis à jour par {@link #keepAlive()} et
     * {@link #checkMcfSynchronizationAge()}. Lu par {@link #getMcfStatus()}
     * sans émettre de nouvelle trame série.
     */
    private volatile boolean lastKnownMcfConnected = false;

    /** Timestamp de la dernière mise à jour de {@link #lastKnownMcfConnected}. */
    private volatile long lastStateUpdateTime = 0L;

    // ═══════════════════════════════════════════════════════════════════════
    // INITIALISATION NON BLOQUANTE
    // ═══════════════════════════════════════════════════════════════════════

    @PostConstruct
    public void initSchedulerState() {
        log.info("Initialisation du contrôleur MCF...");
        Thread checkThread = new Thread(() -> {
            try {
                Thread.sleep(5000);
                log.info("Lancement du check MCF en arrière-plan...");
                triggerManualCheck();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Check MCF interrompu : {}", e.getMessage());
            } catch (Exception e) {
                log.error("Erreur check MCF : {}", e.getMessage());
            }
        }, "mcf-init-check");
        checkThread.setDaemon(true);
        checkThread.start();
        log.info("Check MCF programmé (démarrage dans 5s)");
    }

    // ═══════════════════════════════════════════════════════════════════════
    // VÉRIFICATION QUOTIDIENNE (§2.31)
    // ═══════════════════════════════════════════════════════════════════════

    @Scheduled(cron = "0 0 7 * * ?")
    public void checkMcfSynchronizationAge() {
        // ✅ Mise à jour du cache en même temps que la vérification
        boolean connected = mcfService.isMcfConnected();
        lastKnownMcfConnected = connected;
        lastStateUpdateTime = System.currentTimeMillis();

        if (!connected) {
            this.systemAlertActive = true;
            log.error("ALERTE : MCF injoignable, verrouillage activé.");
            return;
        }

        try {
            ParsedResponse c2 = mcfService.etatConnexion();
            if (c2.isOk() && c2.splitData().length >= 3) {
                String[] f = c2.splitData();
                LocalDateTime lastConn = LocalDateTime.parse(f[2],
                        DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                long days = ChronoUnit.DAYS.between(
                        lastConn.toLocalDate(), LocalDate.now());

                if (days > 7) {
                    this.systemAlertActive = true;
                    log.error("ALERTE CRITIQUE [DGI §2.31] : Audit distant dépassé ({} jours).", days);
                } else {
                    this.systemAlertActive = false;
                    if (days > 1) {
                        // Annexe SECeF C2h : informer l'utilisateur si la dernière connexion date de plus d'1 jour
                        log.warn("Information [Annexe C2h] : dernière connexion DGI il y a {} jours.", days);
                    } else {
                        log.info("Vérification réglementaire OK (Audit il y a {} jours).", days);
                    }
                }
            } else {
                log.warn("Réponse C2h invalide : {}", c2.getData());
                this.systemAlertActive = true;
            }
        } catch (Exception e) {
            this.systemAlertActive = true;
            log.error("ALERTE : Erreur vérification DGI : {}", e.getMessage());
        }
    }

    public boolean isSystemAlertActive() {
        return this.systemAlertActive;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // KEEP-ALIVE ADAPTATIF — Détection automatique de (re)connexion MCF
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Ping périodique intelligent du MCF avec deux régimes :
     *
     * <ul>
     *   <li><b>Mode nominal</b> (MCF joignable) : un ping toutes les
     *       {@value #NORMAL_PING_INTERVAL_MS} ms → trafic minimal, suffisant
     *       pour détecter une panne en < 1 min.</li>
     *   <li><b>Mode reconnexion</b> (MCF injoignable) : un ping toutes les
     *       {@value #RECONNECT_PING_INTERVAL_MS} ms → reprise rapide dès
     *       que le MCF est rebranché.</li>
     * </ul>
     *
     * <p>Le scheduler tourne toutes les {@value #SCHEDULER_TICK_MS} ms ; la
     * méthode décide à chaque tick si un ping doit être émis en fonction du
     * régime courant et du temps écoulé depuis le dernier ping.</p>
     *
     * <p>Met à jour le cache d'état lu par {@link #getMcfStatus()} afin que
     * les appels HTTP à /status n'émettent AUCUNE trame série.</p>
     *
     * <p>Conforme SonarQube java:S2629 (aucun appel de méthode coûteuse dans
     * les arguments de log).</p>
     */
    @Scheduled(fixedDelay = SCHEDULER_TICK_MS)
    public void keepAlive() {
        long now = System.currentTimeMillis();
        long interval = reconnecting ? RECONNECT_PING_INTERVAL_MS : NORMAL_PING_INTERVAL_MS;

        // ─── Faut-il pinguer maintenant ? ───
        if (now - lastPingTime < interval) {
            return;
        }
        lastPingTime = now;

        // ─── Émettre le ping ───
        try {
            mcfService.etatMcf();

            // ✅ Cache : MCF joignable
            lastKnownMcfConnected = true;
            lastStateUpdateTime = System.currentTimeMillis();

            if (reconnecting) {
                log.info("🔗 MCF reconnecté — retour au rythme nominal ({}s)",
                        NORMAL_PING_INTERVAL_MS / 1000);
                reconnecting = false;
            }
        } catch (Exception e) {
            // ✅ Cache : MCF injoignable
            lastKnownMcfConnected = false;
            lastStateUpdateTime = System.currentTimeMillis();

            if (!reconnecting) {
                log.warn("⚠️ MCF injoignable — passage en mode reconnexion rapide ({}s)",
                        RECONNECT_PING_INTERVAL_MS / 1000);
                reconnecting = true;
            }
            // Éviter le flood : message court, en DEBUG
            log.debug("Keep-alive MCF échoué : {}", e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ENDPOINTS DE STATUT
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Retourne l'état MCF en privilégiant le cache (aucune trame série).
     * Si le cache est trop vieux (> {@value #STATE_CACHE_MAX_AGE_MS} ms),
     * on interroge réellement le MCF — cas rare (keep-alive bloqué).
     */
    private boolean getCachedMcfState() {
        long age = System.currentTimeMillis() - lastStateUpdateTime;
        if (age < STATE_CACHE_MAX_AGE_MS) {
            return lastKnownMcfConnected;
        }
        // Cache périmé → interrogation réelle
        boolean online = mcfService.isMcfConnected();
        lastKnownMcfConnected = online;
        lastStateUpdateTime = System.currentTimeMillis();
        return online;
    }

    @GetMapping("/status")
    @Operation(summary = "Statut connexion et verrouillage MCF")
    public ResponseEntity<?> getMcfStatus() {
        // ✅ Lecture du cache : AUCUNE trame série émise
        boolean isOnline = getCachedMcfState();
        long ageMs = System.currentTimeMillis() - lastStateUpdateTime;

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("connected", isOnline);
        resp.put("reconnecting", reconnecting);
        resp.put("state_age_ms", ageMs);
        resp.put("system_blocked", isSystemAlertActive());
        resp.put("timestamp", LocalDateTime.now().toString());

        return ResponseEntity.ok(resp);
    }

    @PostMapping("/check")
    @Operation(summary = "Déclencher manuellement la vérification MCF")
    public ResponseEntity<?> manualCheck() {
        log.info("Vérification manuelle déclenchée via API.");
        triggerManualCheck();
        return ResponseEntity.ok(Map.of(
                "status", "check_triggered",
                "system_blocked", isSystemAlertActive(),
                "timestamp", LocalDateTime.now().toString()));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ENDPOINTS DE TEST DIRECTS (une commande = un endpoint)
    // ═══════════════════════════════════════════════════════════════════════

    @GetMapping("/etat")
    @Operation(summary = "C1h — État de MCF")
    public ResponseEntity<?> cmdEtatMcf() {
        return exec(() -> mcfService.etatMcf());
    }

    @GetMapping("/connexion")
    @Operation(summary = "C2h — État de la connexion au serveur DGI")
    public ResponseEntity<?> cmdEtatConnexion() {
        return exec(() -> mcfService.etatConnexion());
    }

    @GetMapping("/contribuable")
    @Operation(summary = "2Bh — Info contribuable (I0=Nom, I1=Adresse, I2=Ville, I3=Tél, I4=Email)")
    public ResponseEntity<?> cmdInfoContribuable(@RequestParam(defaultValue = "I0") String opt) {
        return exec(() -> mcfService.infoContribuable(opt));
    }

    @PostMapping("/client")
    @Operation(summary = "C3h — Informations du client")
    public ResponseEntity<?> cmdInfoClient(@RequestBody String data) {
        return exec(() -> mcfService.infoClient(data));
    }

    @PostMapping("/debut-facture")
    @Operation(summary = "C0h — Ouvrir une nouvelle facture")
    public ResponseEntity<?> cmdDebutFacture(@RequestBody String data) {
        return exec(() -> mcfService.debutFacture(data));
    }

    @PostMapping("/article")
    @Operation(summary = "31h — Enregistrer un article")
    public ResponseEntity<?> cmdAjouterArticle(@RequestBody String data) {
        return exec(() -> mcfService.ajouterArticle(data));
    }

    @GetMapping("/sous-total")
    @Operation(summary = "33h — Lire le sous-total")
    public ResponseEntity<?> cmdSousTotal() {
        return exec(() -> mcfService.sousTotal());
    }

    @PostMapping("/paiement")
    @Operation(summary = "35h — Enregistrer un paiement")
    public ResponseEntity<?> cmdPaiement(@RequestBody(required = false) String data) {
        return exec(() -> mcfService.paiements(data != null ? data : ""));
    }

    @PostMapping("/commentaire")
    @Operation(summary = "36h — Ajouter un commentaire")
    public ResponseEntity<?> cmdCommentaire(@RequestBody String data) {
        return exec(() -> mcfService.infoSupplementaires(data));
    }

    @PostMapping("/fin-facture")
    @Operation(summary = "38h — CERTIFIER la facture (montant) ou annuler (C)")
    public ResponseEntity<?> cmdFinFacture(@RequestBody String data) {
        return exec(() -> mcfService.finFacture(data));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // TEST COMPLET : flux de bout en bout avec données fictives
    // ═══════════════════════════════════════════════════════════════════════

    @PostMapping("/test-certification")
    @Operation(summary = "TEST — Flux complet C1h→C3h→C0h→31h→33h→35h→38h")
    public ResponseEntity<?> testFullCertificationFlow() {
        try {
            Map<String, Object> steps = new LinkedHashMap<>();

            ParsedResponse c1 = mcfService.etatMcf();
            steps.put("C1h_etat", c1.getData());

            ParsedResponse c2 = mcfService.etatConnexion();
            steps.put("C2h_connexion", c2.getData());

            ParsedResponse c3 = mcfService.infoClient("CC,,,,,,");
            steps.put("C3h_client", c3.getData());

            String c0Data = "1123,Test Op,00012345A,FV,,TTC,SFE-AFRIKLONNYA,TEST-"
                    + System.currentTimeMillis();
            ParsedResponse c0 = mcfService.debutFacture(c0Data);
            steps.put("C0h_debut", c0.getData());

            String artData = "TEST\tLOCBIE,B18.00%1180\t1180*1";
            ParsedResponse art = mcfService.ajouterArticle(artData);
            steps.put("31h_article", art.getData());

            ParsedResponse st = mcfService.sousTotal();
            steps.put("33h_sous_total", st.getData());

            ParsedResponse pay = mcfService.paiements("E1180");
            steps.put("35h_paiement", pay.getData());

            ParsedResponse fin = mcfService.finFacture("1180.00");
            steps.put("38h_certification", fin.getData());

            return ResponseEntity.ok(Map.of(
                    "success", fin.isOk() && !fin.getData().startsWith("E:"),
                    "steps", steps,
                    "timestamp", LocalDateTime.now().toString()));
        } catch (Exception e) {
            log.error("Erreur test certification : {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    @FunctionalInterface
    private interface McfCommand {
        ParsedResponse execute() throws Exception;
    }

    private ResponseEntity<?> exec(McfCommand cmd) {
        try {
            ParsedResponse r = cmd.execute();
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", r.isOk());
            resp.put("nak", r.isNak());
            resp.put("syn", r.isSyn());
            resp.put("seq", String.format("0x%02X", r.getSeq()));
            resp.put("cmd", String.format("0x%02X", r.getCmd()));
            resp.put("data", r.getData());
            resp.put("sta", String.format("0x%012X", r.getSta()));
            resp.put("staDecoded", r.decodeSta());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            log.error("Erreur commande MCF : {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    public void triggerManualCheck() {
        log.info("Vérification manuelle déclenchée.");
        checkMcfSynchronizationAge();
    }
}
