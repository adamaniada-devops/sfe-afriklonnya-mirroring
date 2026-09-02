package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigResponseDTO;
import com.fazecast.jSerialComm.SerialPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

@Service
public class McfCommunicationV1Service {

    private static final Logger log = LoggerFactory.getLogger(McfCommunicationV1Service.class);
    private final McfConfigV1Service mcfConfigService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private SerialPort serialPort;
    private McfConfigResponseDTO currentConfig;

    // Codes des commandes MCF
    public static final byte CMD_CERTIFY_INVOICE = 0x10;
    public static final byte CMD_REPORT_X = 0x21;
    public static final byte CMD_REPORT_Z = 0x22;
    public static final byte CMD_REPORT_A = 0x23;
    public static final byte CMD_STATUS_INFO = 0x01;

    public McfCommunicationV1Service(McfConfigV1Service mcfConfigService) {
        this.mcfConfigService = Objects.requireNonNull(mcfConfigService);
    }

    @PostConstruct
    public void init() {
        log.info("Service de communication MCF prêt. Connexion établie à la demande.");
    }

    /**
     * Récupère la configuration MCF de l'utilisateur courant.
     * Si les paramètres ont changé, ferme l'ancienne connexion.
     */
    private McfConfigResponseDTO getAndCheckCurrentConfig() {
        McfConfigResponseDTO config = mcfConfigService.getCurrentUserConfigOrFirstLine();
        if (config == null) {
            throw new IllegalStateException("Aucune configuration MCF trouvée pour l'utilisateur connecté.");
        }
        if (currentConfig != null && !currentConfig.equals(config)) {
            log.info("Configuration MCF modifiée, reconnexion nécessaire.");
            closePort();
            currentConfig = null;
        }
        currentConfig = config;
        return config;
    }

    private synchronized void initSerialPort(McfConfigResponseDTO config) {
        if (serialPort != null && serialPort.isOpen()) {
            return;
        }

        String mode = config.getMode();
        if ("serial".equalsIgnoreCase(mode)) {
            String portName = config.getSerialPortName();
            Integer baudRate = config.getSerialBaudRate();
            Integer dataBits = config.getSerialDataBits();
            Integer stopBits = config.getSerialStopBits();
            String parity = config.getSerialParity();

            if (portName == null || baudRate == null) {
                throw new IllegalStateException("Configuration série incomplète : portName et baudRate requis.");
            }

            serialPort = SerialPort.getCommPort(portName);
            serialPort.setBaudRate(baudRate);
            serialPort.setNumDataBits(dataBits != null ? dataBits : 8);
            serialPort.setNumStopBits(stopBits != null ? stopBits : 1);

            int parityMode;
            if ("even".equalsIgnoreCase(parity)) parityMode = SerialPort.EVEN_PARITY;
            else if ("odd".equalsIgnoreCase(parity)) parityMode = SerialPort.ODD_PARITY;
            else if ("mark".equalsIgnoreCase(parity)) parityMode = SerialPort.MARK_PARITY;
            else if ("space".equalsIgnoreCase(parity)) parityMode = SerialPort.SPACE_PARITY;
            else parityMode = SerialPort.NO_PARITY;
            serialPort.setParity(parityMode);

            serialPort.setComPortTimeouts(SerialPort.TIMEOUT_READ_BLOCKING, 3000, 0);

            if (serialPort.openPort()) {
                log.info("Connexion série établie sur {}", portName);
            } else {
                throw new IllegalStateException("Impossible d'ouvrir le port série MCF : " + portName);
            }
        } else if ("network".equalsIgnoreCase(mode)) {
            throw new UnsupportedOperationException("Mode réseau non encore implémenté.");
        } else {
            throw new IllegalStateException("Mode de connexion invalide : " + mode);
        }
    }

    private void closePort() {
        if (serialPort != null && serialPort.isOpen()) {
            serialPort.closePort();
            log.info("Port série MCF fermé.");
        }
        serialPort = null;
    }

    private void ensurePortIsOpen() {
        McfConfigResponseDTO config = getAndCheckCurrentConfig();
        if (serialPort == null || !serialPort.isOpen()) {
            initSerialPort(config);
        }
    }

    // ------------------- Encapsulation des trames binaires -------------------
    private byte[] wrapInBinaryFrame(String payloadStr, byte commandType) {
        byte[] payloadBytes = payloadStr.getBytes(StandardCharsets.UTF_8);
        int len = payloadBytes.length;
        if (len > 0xFFFF) {
            throw new IllegalArgumentException("Payload trop grande (max 65535)");
        }
        byte[] frame = new byte[1 + 1 + 2 + len + 1 + 1];
        frame[0] = 0x02; // STX
        frame[1] = commandType;
        frame[2] = (byte) ((len >> 8) & 0xFF);
        frame[3] = (byte) (len & 0xFF);
        System.arraycopy(payloadBytes, 0, frame, 4, len);
        byte lrc = commandType;
        for (int i = 0; i < len; i++) {
            lrc ^= payloadBytes[i];
        }
        frame[4 + len] = lrc;
        frame[4 + len + 1] = 0x03; // ETX
        return frame;
    }

    private String readAndUnwrapBinaryFrame() throws Exception {
        byte[] header = new byte[4];
        readBytesWithAndVerify(header, 4);
        if (header[0] != 0x02) {
            throw new IllegalStateException("STX manquant");
        }
        byte cmd = header[1];
        int length = ((header[2] & 0xFF) << 8) | (header[3] & 0xFF);
        byte[] rest = new byte[length + 2];
        readBytesWithAndVerify(rest, length + 2);
        if (rest[length + 1] != 0x03) {
            throw new IllegalStateException("ETX manquant");
        }
        byte lrcCalculated = cmd;
        for (int i = 0; i < length; i++) {
            lrcCalculated ^= rest[i];
        }
        byte lrcReceived = rest[length];
        if (lrcCalculated != lrcReceived) {
            throw new SecurityException("Erreur LRC (checksum)");
        }
        return new String(rest, 0, length, StandardCharsets.UTF_8);
    }

    private void readBytesWithAndVerify(byte[] buffer, int bytesToRead) throws Exception {
        int totalRead = 0;
        int attempts = 0;
        while (totalRead < bytesToRead && attempts < 10) {
            int read = serialPort.readBytes(buffer, bytesToRead - totalRead, totalRead);
            if (read > 0) {
                totalRead += read;
            } else {
                attempts++;
                Thread.sleep(50);
            }
        }
        if (totalRead != bytesToRead) {
            throw new IllegalStateException("Timeout lecture série");
        }
    }

    // ------------------- Méthodes publiques -------------------
    public synchronized String sendInvoiceToMcf(String invoiceJson) {
        ensurePortIsOpen();
        try {
            byte[] txFrame = wrapInBinaryFrame(invoiceJson, CMD_CERTIFY_INVOICE);
            serialPort.writeBytes(txFrame, txFrame.length);
            String response = readAndUnwrapBinaryFrame();
            validateMcfSecurityElements(response);
            return response;
        } catch (Exception e) {
            log.error("Erreur certification : {}", e.getMessage());
            throw new RuntimeException("Erreur communication MCF", e);
        }
    }

    public synchronized String executeMcfReport(String reportType) {
        ensurePortIsOpen();
        try {
            byte cmdCode;
            switch (reportType.toUpperCase()) {
                case "X": cmdCode = CMD_REPORT_X; break;
                case "Z": cmdCode = CMD_REPORT_Z; break;
                case "A": cmdCode = CMD_REPORT_A; break;
                case "STATUS_INFO": cmdCode = CMD_STATUS_INFO; break;
                default: throw new IllegalArgumentException("Type de rapport inconnu : " + reportType);
            }
            byte[] txFrame = wrapInBinaryFrame("{}", cmdCode);
            serialPort.writeBytes(txFrame, txFrame.length);
            return readAndUnwrapBinaryFrame();
        } catch (Exception e) {
            throw new RuntimeException("Erreur exécution rapport MCF", e);
        }
    }

    public LocalDate getLastRemoteAuditDate() throws Exception {
        String statusData = executeMcfReport("STATUS_INFO");
        JsonNode root = objectMapper.readTree(statusData);
        String dateStr = root.path("compteurs").path("date_dernier_audit_distance").asText();
        return LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
    }

    public boolean isMcfConnected() {
        try {
            ensurePortIsOpen();
            String status = executeMcfReport("STATUS_INFO");
            return status != null && !status.isEmpty();
        } catch (Exception e) {
            log.warn("MCF non joignable : {}", e.getMessage());
            return false;
        }
    }

    private void validateMcfSecurityElements(String responseJson) throws Exception {
        JsonNode root = objectMapper.readTree(responseJson);
        if (!root.has("code_secef") || !root.has("signature") || !root.has("qr_code") || !root.has("compteurs")) {
            throw new IllegalStateException("Éléments de sécurité manquants dans la réponse MCF");
        }
        String qrContent = root.get("qr_code").asText();
        if (!qrContent.startsWith("BFSECEF;")) {
            throw new IllegalArgumentException("QR code invalide (norme §2.30)");
        }
    }

    @PreDestroy
    public void close() {
        closePort();
    }
}
