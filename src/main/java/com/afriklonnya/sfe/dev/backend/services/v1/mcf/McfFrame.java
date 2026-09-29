package com.afriklonnya.sfe.dev.backend.services.v1.mcf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Utilitaire de construction et parsing des trames SFE ↔ MCF
 * Conforme au protocole SECeF BF ST 1.1 (Annexe Protocoles MCF-SFE).
 *
 * Format de commande :
 *   SOH | LEN | SEQ | CMD | DATA | AMB | BCC | ETX
 *   01h | 20h+val | 20h+val | 20h-FFh | 0-200 | 05h | ASCII(4) | 03h
 *
 * Format de réponse :
 *   [NAK|SYN]* | SOH | LEN | SEQ | CMD | DATA | BRK | STA(6) | AMB | BCC | ETX
 */
public class McfFrame {

    // ─── Caractères de contrôle ───
    public static final byte SOH = 0x01;
    public static final byte ETX = 0x03;
    public static final byte BRK = 0x04;   // délimiteur de réponse
    public static final byte AMB = 0x05;   // délimiteur de commande
    public static final byte NAK = 0x15;   // Negative Acknowledge
    public static final byte SYN = 0x16;   // Synchronisation (attente)

    // ─── Décalages ASCII ───
    public static final int LEN_SEQ_OFFSET   = 0x20;  // LEN et SEQ sont décalés de +0x20
    public static final int BCC_DIGIT_OFFSET = 0x30;  // Chaque digit hex BCC = 0x30 + valeur

    // ─── Tailles fixes ───
    private static final int CMD_OVERHEAD  = 4;   // LEN(1) + SEQ(1) + CMD(1) + AMB(1)
    private static final int RESP_OVERHEAD = 11;  // LEN(1) + SEQ(1) + CMD(1) + BRK(1) + STA(6) + AMB(1)
    private static final int STA_SIZE      = 6;
    private static final int MIN_CMD_LEN   = 6;   // SOH + LEN + SEQ + CMD + AMB + BCC(4) + ETX = 10 min
    private static final int MIN_RESP_LEN  = 17;  // SOH + LEN + SEQ + CMD + BRK + STA(6) + AMB + BCC(4) + ETX = 18 min

    /** Valeur nominale du STA renvoyée par le MCF FIS-NANO quand tout va bien. */
    private static final long STA_IDLE = 0x808080808080L;

    // ═══════════════════════════════════════════════════════════════════════
    // CONSTRUCTION D'UNE COMMANDE
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Construit une trame de commande SFE → MCF.
     *
     * @param seq  Numéro de série (0x20-0xFF)
     * @param cmd  Code commande (0xC1, 0xC0, 0x31, 0x33, 0x35, 0x36, 0x38, 0xC3, 0x2B, 0xC2)
     * @param data Payload (String, max 200 octets)
     * @return Trame binaire prête à envoyer
     */
    public static byte[] buildCommand(int seq, byte cmd, String data) {
        byte[] dataBytes = (data != null ? data : "").getBytes(StandardCharsets.UTF_8);
        if (dataBytes.length > 200) {
            throw new IllegalArgumentException("Payload trop grand (max 200) : " + dataBytes.length);
        }
        if (seq < 0x20 || seq > 0xFF) {
            throw new IllegalArgumentException("SEQ doit être entre 0x20 et 0xFF : 0x"
                    + String.format("%02X", seq));
        }

        // LEN = nb d'octets de LEN à AMB (inclus) = LEN(1) + SEQ(1) + CMD(1) + DATA(n) + AMB(1)
        int lenValue = CMD_OVERHEAD + dataBytes.length;
        int lenByte  = lenValue + LEN_SEQ_OFFSET;

        // Corps : LEN + SEQ + CMD + DATA + AMB
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(lenByte);
        body.write(seq);
        body.write(cmd);
        if (dataBytes.length > 0) body.write(dataBytes, 0, dataBytes.length);
        body.write(AMB);

        // BCC = somme des octets de LEN à AMB
        byte[] bodyBytes = body.toByteArray();
        int sum = 0;
        for (byte b : bodyBytes) sum += (b & 0xFF);
        byte[] bccBytes = encodeBcc(sum);

        // Assemblage final
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        frame.write(SOH);
        frame.write(bodyBytes, 0, bodyBytes.length);
        frame.write(bccBytes, 0, 4);
        frame.write(ETX);

        return frame.toByteArray();
    }

    /**
     * Encode un entier en 4 digits hexadécimaux, chacun décalé de 0x30.
     * Exemple : 0x03D3 → 30h 33h 3Dh 33h
     */
    private static byte[] encodeBcc(int value) {
        String hex = String.format("%04X", value & 0xFFFF);
        byte[] result = new byte[4];
        for (int i = 0; i < 4; i++) {
            int digit = Character.digit(hex.charAt(i), 16);
            result[i] = (byte) (BCC_DIGIT_OFFSET + digit);
        }
        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PARSING D'UNE RÉPONSE
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Parse une réponse MCF.
     * Gère les préfixes NAK (0x15) et SYN (0x16) qui peuvent précéder une trame.
     */
    public static ParsedResponse parseResponse(byte[] raw) throws McfProtocolException {
        if (raw == null || raw.length == 0) {
            throw new McfProtocolException("Réponse vide");
        }

        // ─── ÉTAPE 1 : Sauter les NAK/SYN en préfixe ───
        int offset = 0;
        boolean hasNakPrefix = false;
        boolean hasSynPrefix = false;
        while (offset < raw.length && (raw[offset] == NAK || raw[offset] == SYN)) {
            if (raw[offset] == NAK) hasNakPrefix = true;
            if (raw[offset] == SYN) hasSynPrefix = true;
            offset++;
        }

        // Cas 1 : uniquement NAK/SYN (pas de trame derrière)
        if (offset >= raw.length) {
            if (hasNakPrefix) return ParsedResponse.nak();
            return ParsedResponse.syn();
        }

        // ─── ÉTAPE 2 : Chercher SOH à partir de offset ───
        int sohPos = -1;
        for (int i = offset; i < raw.length; i++) {
            if (raw[i] == SOH) { sohPos = i; break; }
        }
        if (sohPos == -1) {
            throw new McfProtocolException(String.format(
                    "SOH introuvable dans la réponse (NAK préfixe=%s, %d octets reçus)",
                    hasNakPrefix, raw.length));
        }

        // ─── ÉTAPE 3 : Chercher ETX à partir de la fin ───
        int etxPos = raw.length - 1;
        while (etxPos > sohPos && raw[etxPos] != ETX) etxPos--;
        if (raw[etxPos] != ETX) {
            throw new McfProtocolException("ETX introuvable dans la réponse");
        }

        // ─── ÉTAPE 4 : Extraire la trame propre entre SOH et ETX ───
        int frameLen = etxPos - sohPos + 1;
        byte[] frame = new byte[frameLen];
        System.arraycopy(raw, sohPos, frame, 0, frameLen);

        // ─── ÉTAPE 5 : Parser la trame ───
        return parseCleanFrame(frame, hasNakPrefix);
    }

    /**
     * Parse une trame propre (commençant par SOH, se terminant par ETX).
     */
    private static ParsedResponse parseCleanFrame(byte[] frame, boolean nakPrefix)
            throws McfProtocolException {

        if (frame.length < MIN_RESP_LEN) {
            throw new McfProtocolException("Trame trop courte : " + frame.length
                    + " octets (min " + MIN_RESP_LEN + ")");
        }
        if (frame[0] != SOH) {
            throw new McfProtocolException(String.format("SOH manquant (reçu 0x%02X)", frame[0]));
        }
        if (frame[frame.length - 1] != ETX) {
            throw new McfProtocolException(String.format("ETX manquant (reçu 0x%02X)",
                    frame[frame.length - 1]));
        }

        // LEN avec décalage +0x20
        int lenByte  = frame[1] & 0xFF;
        int lenValue = lenByte - LEN_SEQ_OFFSET;
        if (lenValue < RESP_OVERHEAD) {
            throw new McfProtocolException(String.format(
                    "LEN trop petit : %d (min %d)", lenValue, RESP_OVERHEAD));
        }

        int seq  = frame[2] & 0xFF;
        byte cmd = frame[3];

        // DATA length = LEN - RESP_OVERHEAD
        int dataLen = lenValue - RESP_OVERHEAD;
        byte[] data = new byte[dataLen];
        if (dataLen > 0) System.arraycopy(frame, 4, data, 0, dataLen);

        // Vérifier BRK
        int pos = 4 + dataLen;
        if (frame[pos] != BRK) {
            throw new McfProtocolException(String.format(
                    "BRK manquant à la position %d (reçu 0x%02X)", pos, frame[pos]));
        }

        // STA (6 octets)
        byte[] sta = new byte[STA_SIZE];
        System.arraycopy(frame, pos + 1, sta, 0, STA_SIZE);
        long staValue = 0;
        for (int i = 0; i < STA_SIZE; i++) {
            staValue = (staValue << 8) | (sta[i] & 0xFF);
        }

        // Vérifier AMB
        int ambPos = pos + 1 + STA_SIZE;
        if (frame[ambPos] != AMB) {
            throw new McfProtocolException(String.format(
                    "AMB manquant à la position %d (reçu 0x%02X)", ambPos, frame[ambPos]));
        }

        // Décoder BCC (4 digits ASCII)
        int bccPos = ambPos + 1;
        int bccCalculated = 0;
        for (int i = 0; i < 4; i++) {
            int digit = (frame[bccPos + i] & 0xFF) - BCC_DIGIT_OFFSET;
            if (digit < 0 || digit > 15) {
                throw new McfProtocolException(String.format(
                        "BCC invalide : digit 0x%02X à la position %d",
                        frame[bccPos + i], bccPos + i));
            }
            bccCalculated = (bccCalculated << 4) | digit;
        }

        // Vérification BCC (non bloquante — log informatif)
        int sumActual = 0;
        for (int i = 1; i <= ambPos; i++) sumActual += (frame[i] & 0xFF);
        if (sumActual != bccCalculated) {
            System.err.printf("⚠️ BCC mismatch : calculé=0x%04X, reçu=0x%04X%n",
                    sumActual, bccCalculated);
        }

        return new ParsedResponse(
                seq, cmd,
                new String(data, StandardCharsets.UTF_8),
                staValue,
                nakPrefix,
                false
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CLASSE PARSEDRESPONSE
    // ═══════════════════════════════════════════════════════════════════════

    public static class ParsedResponse {
        private final int seq;
        private final byte cmd;
        private final String data;
        private final long sta;
        private final boolean nak;
        private final boolean syn;

        private ParsedResponse(int seq, byte cmd, String data, long sta,
                               boolean nak, boolean syn) {
            this.seq = seq;
            this.cmd = cmd;
            this.data = data;
            this.sta = sta;
            this.nak = nak;
            this.syn = syn;
        }

        public static ParsedResponse nak() {
            return new ParsedResponse(-1, (byte) 0, "", 0, true, false);
        }

        public static ParsedResponse syn() {
            return new ParsedResponse(-1, (byte) 0, "", 0, false, true);
        }

        public int getSeq()     { return seq; }
        public byte getCmd()    { return cmd; }
        public String getData() { return data; }
        public long getSta()    { return sta; }
        public boolean isNak()  { return nak; }
        public boolean isSyn()  { return syn; }
        public boolean isOk()   { return !nak && !syn; }

        /** Split sur virgule (format CSV DATAMEGA). */
        public String[] splitData() {
            return data.isEmpty() ? new String[0] : data.split(",", -1);
        }

        /**
         * Décode les 6 octets STA selon §6 du protocole SECeF BF ST 1.1.
         *
         * <p><b>Cas nominal MCF FIS-NANO</b> : un STA de {@code 0x808080808080}
         * (les 6 octets à 0x80) correspond à l'état "aucun problème / idle".
         * Ce pattern est renvoyé par le MCF quand aucune anomalie n'est détectée,
         * il ne doit PAS être affiché comme "STA inconnu".</p>
         */
        public String decodeSta() {
            if (sta == 0) return "✅ Aucun problème";

            // ─── Cas nominal MCF FIS-NANO : STA = 0x808080808080 ───
            if (sta == STA_IDLE) return "✅ Aucun problème (idle)";

            byte[] b = new byte[6];
            for (int i = 0; i < 6; i++) {
                b[i] = (byte) ((sta >> ((5 - i) * 8)) & 0xFF);
            }

            // ─── Cas tolérant : tous les octets à 0x80 ou 0x00 ───
            boolean allIdleBytes = true;
            for (byte value : b) {
                if (value != (byte) 0x80 && value != 0) {
                    allIdleBytes = false;
                    break;
                }
            }
            if (allIdleBytes) return "✅ Aucun problème (idle)";

            StringBuilder sb = new StringBuilder();

            // OCTET 1 — Erreurs générales
            if ((b[0] & 0x20) != 0) sb.append("⚠️ Erreur générale (bit 5). ");
            if ((b[0] & 0x04) != 0) sb.append("⚠️ Date/heure non réglée. ");
            if ((b[0] & 0x02) != 0) sb.append("❌ Commande non valide. ");
            if ((b[0] & 0x01) != 0) sb.append("❌ Erreur de syntaxe. ");

            // OCTET 2 — États machine
            if ((b[1] & 0x10) != 0) sb.append("📋 Rapport quotidien à faire. ");
            if ((b[1] & 0x04) != 0) sb.append("⚠️ Mémoire réinitialisée. ");
            if ((b[1] & 0x02) != 0) sb.append("❌ Commande interdite dans l'état actuel. ");

            // OCTET 3 — Facture en cours
            if ((b[2] & 0x08) != 0) sb.append("⚠️ Facture déjà ouverte. ");

            // OCTET 5 — Mémoire interne
            if ((b[4] & 0x10) != 0) sb.append("❌ Mémoire pleine. ");
            if ((b[4] & 0x08) != 0) sb.append("⚠️ Moins de 50 enregistrements disponibles. ");
            if ((b[4] & 0x04) != 0) sb.append("❌ Échec d'enregistrement mémoire. ");

            return sb.length() == 0
                    ? "STA inconnu (0x" + String.format("%012X", sta) + ")"
                    : sb.toString().trim();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // EXCEPTION
    // ═══════════════════════════════════════════════════════════════════════

    public static class McfProtocolException extends Exception {
        public McfProtocolException(String message) { super(message); }
        public McfProtocolException(String message, Throwable cause) { super(message, cause); }
    }
}
