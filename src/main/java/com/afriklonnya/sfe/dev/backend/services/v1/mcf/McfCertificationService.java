package com.afriklonnya.sfe.dev.backend.services.v1.mcf;

import com.afriklonnya.sfe.dev.backend.entities.*;
import com.afriklonnya.sfe.dev.backend.entities.embeddables.SecurityElements;
import com.afriklonnya.sfe.dev.backend.enums.InvoiceType;
import com.afriklonnya.sfe.dev.backend.enums.PriceMode;
import com.afriklonnya.sfe.dev.backend.repositories.InvoiceRepository;
import com.afriklonnya.sfe.dev.backend.services.v1.McfCommunicationV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.mcf.McfFrame.ParsedResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Orchestre la certification d'une facture selon le flux SECeF BF ST 1.1 :
 *   C1h → C3h → C0h → 31h(×N) → 36h* → 33h → 35h → 38h
 *
 * Toutes les corrections issues des tests d'intégration MCF DATAMEGA FIS-NANO sont appliquées :
 *  - Format de trame : SOH+LEN(+0x20)+SEQ+CMD+DATA+AMB+BCC+ETX
 *  - CC → payload vide en C3h
 *  - C0h : format vente (7 champs) vs avoir (9 champs)
 *  - PMODE forcé à TTC (cohérent avec les montants TTC envoyés)
 *  - 31h : NOM[LF]DESC[TAB]TYPE,TAX TR%MON[TAB]PR*QT
 *  - MON et PR toujours en TTC
 *  - 38h : ordre réel FC,TC,FT,DT,MID,IFU,SIG,FN (inversion SIG/FN vs tableau spec)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class McfCertificationService {

    private final McfCommunicationV1Service mcf;
    private final InvoiceRepository invoiceRepository;

    /**
     * Résultat complet d'une certification.
     * Tous les champs proviennent de la réponse à la commande 38h.
     */
    public record CertificationResult(
            String codeSecef,            // SIG = Code SECeF/DGI (généré par le MCF)
            String identifiantMachine,   // MID = NIM-ACNT
            String ifu,
            String numeroFacture,        // FN = numéro de la facture SFE
            LocalDateTime dateCertification,  // DT
            String compteurParType,      // FC
            String compteurTotal,        // TC
            String typeFacture           // FT
    ) {}

    // ═══════════════════════════════════════════════════════════════════════
    // MÉTHODE PRINCIPALE
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Certifie une facture. Toute la séquence est exécutée sous le verrou du bus MCF
     * pour éviter qu'un C1h de supervision ne ferme la facture ouverte entre deux commandes.
     */
    public CertificationResult certify(Invoice invoice) throws Exception {
        return mcf.withBusLock(() -> certifyLocked(invoice));
    }

    private CertificationResult certifyLocked(Invoice invoice) throws Exception {

        // ─── [0/8] Contrôle préalable : aucune commande MCF tant que la facture est incohérente ───
        // Une erreur après le C0h laisse la facture ouverte côté MCF : on vérifie donc d'abord.
        assertLinesMatchTaxGroups(invoice);

        // ─── [1/8] C1h — État du MCF + récupération IFU/MID ───
        log.info("═══════ [1/8] C1h — Vérification de l'état du MCF ═══════");
        ParsedResponse etat = mcf.etatMcf();
        if (!etat.isOk()) {
            throw new RuntimeException("MCF non disponible : " + etat.getData());
        }
        String[] etatFields = etat.splitData();
        if (etatFields.length < 3) {
            throw new RuntimeException("Réponse C1h invalide : " + etat.getData());
        }
        String mid    = etatFields[0];
        String mcfIfu = etatFields[1];
        String dt     = etatFields[2];
        log.info("   → MID={} IFU_MCF={} DT={}", mid, mcfIfu, dt);

        String ourIfu = invoice.getTaxpayer().getIfu();
        if (!mcfIfu.equalsIgnoreCase(ourIfu)) {
            log.warn("   ⚠️ IFU MCF ({}) ≠ IFU facture ({}). Utilisation de l'IFU du MCF.",
                    mcfIfu, ourIfu);
        }

        // ─── [2/8] C3h — Informations du client ───
        log.info("═══════ [2/8] C3h — Informations du client ═══════");
        String clientData = buildClientData(invoice.getCustomer());
        log.debug("   C3h payload : '{}'", clientData);
        ParsedResponse clientResp = mcf.infoClient(clientData);
        if (!clientResp.isOk() || !clientResp.getData().startsWith("R")) {
            throw new RuntimeException("C3h échoué : " + clientResp.getData());
        }
        log.info("   ✅ Client enregistré");

        // ─── [3/8] C0h — Ouverture de la facture ───
        log.info("═══════ [3/8] C0h — Ouverture de la facture ═══════");
        String c0Data = buildC0Data(invoice, mcfIfu);
        log.info("   C0h payload : '{}'", c0Data);
        ParsedResponse c0Resp = mcf.debutFacture(c0Data);
        if (!c0Resp.isOk() || c0Resp.getData().startsWith("E:")) {
            throw new RuntimeException("C0h échoué : " + c0Resp.getData());
        }
        String[] c0Fields = c0Resp.splitData();
        String fc = c0Fields.length > 0 ? c0Fields[0] : "";
        String tc = c0Fields.length > 1 ? c0Fields[1] : "";
        log.info("   → FC={} TC={}", fc, tc);

        // ─── [4/8] 31h — Ajout des articles ───
        log.info("═══════ [4/8] 31h — Ajout de {} article(s) ═══════",
                invoice.getLines().size());
        for (InvoiceLine line : invoice.getLines()) {
            String articleData = buildArticleData(line);
            log.info("   31h payload : '{}'",
                    articleData.replace("\t", "<TAB>").replace("\n", "<LF>"));
            ParsedResponse artResp = mcf.ajouterArticle(articleData);
            if (!artResp.isOk() || artResp.getData().startsWith("E:")) {
                throw new RuntimeException("31h échoué pour '"
                        + line.getItemDesignation() + "' : " + artResp.getData());
            }
            log.info("   ✅ Article '{}' → {}",
                    line.getItemDesignation(), artResp.getData());
        }

        // ─── [5/8] 36h — Commentaires (optionnel) ───
        if (invoice.getComments() != null && !invoice.getComments().isEmpty()) {
            log.info("═══════ [5/8] 36h — Commentaires ({} ligne(s)) ═══════",
                    invoice.getComments().size());
            for (CommentLine c : invoice.getComments()) {
                String d = escapeSpecialChars(c.getCode()) + ","
                        + escapeSpecialChars(c.getContent() != null ? c.getContent() : "");
                ParsedResponse cmtResp = mcf.infoSupplementaires(d);
                if (!cmtResp.isOk()) {
                    log.warn("   ⚠️ Commentaire '{}' rejeté : {}",
                            c.getCode(), cmtResp.getData());
                }
            }
        } else {
            log.info("═══════ [5/8] 36h — (aucun commentaire) ═══════");
        }

        // ─── [6/8] 33h — Sous-total ───
        log.info("═══════ [6/8] 33h — Sous-total ═══════");
        ParsedResponse st = mcf.sousTotal();
        if (!st.isOk() || st.getData().startsWith("E:")) {
            throw new RuntimeException("33h échoué : " + st.getData());
        }
        String[] stFields = st.splitData();
        String montantTotal = stFields.length > 0 ? stFields[0] : "";
        log.info("   → Montant total TTC = {}", montantTotal);

        // ─── [7/8] 35h — Paiements ───
        log.info("═══════ [7/8] 35h — Paiements ═══════");
        if (invoice.getPayments() != null && !invoice.getPayments().isEmpty()) {
            for (Payment p : invoice.getPayments()) {
                String payData = mapPaymentMode(p.getPaymentMode())
                        + formatAmount(p.getAmount());
                log.debug("   35h payload : '{}'", payData);
                ParsedResponse payResp = mcf.paiements(payData);
                if (!payResp.isOk()) {
                    throw new RuntimeException("35h échoué : " + payResp.getData());
                }
                log.info("   ✅ Paiement {} → {}", payData, payResp.getData());
            }
        } else {
            log.info("   → Aucun paiement explicite, MCF enregistre en espèces par défaut");
            ParsedResponse payResp = mcf.paiements("");
            if (!payResp.isOk()) {
                throw new RuntimeException("35h échoué : " + payResp.getData());
            }
        }

        // ─── [8/8] 38h — FIN DE FACTURE → CERTIFICATION ───
        log.info("═══════ [8/8] 38h — Certification ═══════");
        String mv = formatAmount(invoice.getTotalTTC());
        log.info("   38h payload : '{}'", mv);
        ParsedResponse certif = mcf.finFacture(mv);
        if (!certif.isOk() || certif.getData().startsWith("E:")) {
            throw new RuntimeException("38h échoué : " + certif.getData());
        }

        // ─── Parsing de la réponse 38h ───
        // ⚠️ CORRECTIF : L'ordre RÉEL des champs est :
        //    FC, TC, FT, DT, MID, IFU, SIG, FN
        // Le tableau en-tête de la spec §4.4 dit {FC},{TC},{FT},{DT},{MID},{NIF},{FN},{SIG}
        // mais l'exemple officiel (page 22) prouve que SIG et FN sont inversés.
        String[] f = certif.splitData();
        if (f.length < 8) {
            throw new RuntimeException("Réponse 38h incomplète (" + f.length
                    + " champs) : " + certif.getData());
        }

        CertificationResult result = new CertificationResult(
                f[6],   // SIG = Code SECeF/DGI (chaîne aléatoire type D357MYBKF...)
                f[4],   // MID = NIM-ACNT
                f[5],   // IFU
                f[7],   // FN = numéro de facture SFE (notre SEED-***)
                LocalDateTime.parse(f[3], DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                f[0],   // FC
                f[1],   // TC
                f[2]    // FT
        );

        log.info("🎉 CERTIFICATION RÉUSSIE !");
        log.info("   Code SECeF      : {}", result.codeSecef());
        log.info("   Identifiant MCF : {}", result.identifiantMachine());
        log.info("   N° facture SFE  : {}", result.numeroFacture());
        log.info("   Compteurs       : {}/{} {}",
                result.compteurParType(), result.compteurTotal(), result.typeFacture());
        log.info("   Date certif.    : {}", result.dateCertification());

        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HELPERS DE CONSTRUCTION DES PAYLOADS
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Construit le payload C3h — Informations du client.
     *
     * Règles (spec §4.4) :
     *  - Si CTYPE=CC (Client Comptant) → envoyer CHAÎNE VIDE
     *  - Sinon → format : CTYPE,CIFU,CNOM,CADD,CTEL,CEML,CRCCM
     *  - Les caractères spéciaux doivent être échappés (§4.2)
     */
    private String buildClientData(Customer c) {
        if (c == null || c.getCustomerType() == null) {
            return "";
        }
        String type = c.getCustomerType().name();
        if ("CC".equalsIgnoreCase(type)) {
            log.debug("   Client type CC → payload vide");
            return "";
        }

        return String.format("%s,%s,%s,%s,%s,%s,%s",
                type,
                escapeSpecialChars(c.getIfu()),
                escapeSpecialChars(c.getName()),
                escapeSpecialChars(c.getAddress()),
                escapeSpecialChars(c.getPhone()),
                escapeSpecialChars(c.getEmail()),
                escapeSpecialChars(c.getRccm()));
    }

    /**
     * Résout la référence RN d'un avoir au format NIM-ACNT-CT (spec C0h, Annexe Protocoles v1.1) :
     * NIM-ACNT de la machine qui a certifié la facture d'origine, suivi de son compteur total TC.
     *
     * @throws IllegalStateException si la facture d'origine est introuvable ou non certifiée
     */
    private String resolveAvoirReference(Invoice inv) {
        String original = inv.getOriginalInvoiceNumber();
        if (original == null || original.isBlank() || "RRR".equals(original)) {
            return "RRR";
        }
        Invoice ref = invoiceRepository.findByInvoiceNumberAndYear(original, inv.getYear())
                .orElseThrow(() -> new IllegalStateException(
                        "Facture d'origine introuvable : " + original));
        SecurityElements sec = ref.getSecurityElements();
        if (sec == null || sec.getIdentifiantMachine() == null || sec.getCompteurs() == null) {
            throw new IllegalStateException(
                    "Facture d'origine non certifiée : " + original);
        }
        // compteurs = "FC/TC TYPE" (ex. "1/18 EV") → TC = 18
        String[] parts = sec.getCompteurs().split("[/ ]");
        if (parts.length < 2) {
            throw new IllegalStateException(
                    "Compteurs de la facture d'origine illisibles : " + original);
        }
        return sec.getIdentifiantMachine() + "-" + parts[1];
    }

    /**
     * Construit le payload C0h — Début de facture.
     *
     * Format VENTE (FV, FT, EV, ET) : OPID,OPN,IFU,VT,PMODE,ISF,FN
     * Format AVOIR (FA, EA)         : OPID,OPN,IFU,RT,RR,RN,PMODE,ISF,FN
     *
     * ⚠️ PMODE forcé à TTC car nos montants 31h sont toujours en TTC.
     */
    private String buildC0Data(Invoice inv, String mcfIfu) {
        StringBuilder sb = new StringBuilder();

        // OPID — Identifiant de l'opérateur (16 chars max)
        sb.append(escapeSpecialChars("1123")).append(",");
        // OPN — Nom de l'opérateur (32 chars max)
        String operatorName = inv.getOperatorName() != null && !inv.getOperatorName().isBlank()
                ? inv.getOperatorName() : "Operateur";
        if (operatorName.length() > 32) {
            operatorName = operatorName.substring(0, 32);
        }
        sb.append(escapeSpecialChars(operatorName)).append(",");
        // IFU — IFU DU MCF (obligatoire)
        sb.append(escapeSpecialChars(mcfIfu)).append(",");

        boolean isAvoir = inv.getInvoiceType() == InvoiceType.FA
                       || inv.getInvoiceType() == InvoiceType.EA;

        if (isAvoir) {
            // RT — Type de facture d'avoir
            sb.append(inv.getInvoiceType().getCode()).append(",");
            // RR — Nature de facture d'avoir (COR, RAN, RAM, RRR)
            String rr = inv.getAvoirNature() != null ? inv.getAvoirNature().name() : "COR";
            sb.append(rr).append(",");
            // RN — Référence de la facture de vente : NIM-ACNT-CT (cf. spec C0h), ou RRR
            sb.append(escapeSpecialChars(resolveAvoirReference(inv))).append(",");
        } else {
            // VT — Type de facture de vente
            sb.append(inv.getInvoiceType().getCode()).append(",");
        }

        // PMODE — Toujours TTC (cohérent avec les montants 31h)
        // PMODE — Toujours TTC (cohérent avec les montants 31h)
        sb.append("TTC").append(",");

        // ISF — Identifiant du SFE
        sb.append(escapeSpecialChars("SFE-AFRIKLONNYA")).append(",");

        // FN — Numéro de facture du SFE
        sb.append(escapeSpecialChars(inv.getInvoiceNumber()));

        return sb.toString();
    }

    /**
     * Vérifie que le taux de TVA de chaque ligne correspond au groupe de taxation de son article.
     * Le MCF refuse une ligne dont le taux ne correspond pas à son groupe (« Tax rate mismatch »),
     * et cette erreur survient après l'ouverture de la facture. On la détecte donc avant.
     *
     * @throws IllegalStateException si une ligne a un taux incohérent avec son groupe
     */
    private void assertLinesMatchTaxGroups(Invoice invoice) {
        for (InvoiceLine line : invoice.getLines()) {
            if (line.getItem() == null || line.getItem().getDefaultTaxGroup() == null) {
                continue;
            }
            BigDecimal expected = line.getItem().getDefaultTaxGroup().getVatRate();
            BigDecimal actual = line.getVatRate() != null ? line.getVatRate() : BigDecimal.ZERO;
            if (expected != null && actual.compareTo(expected) != 0) {
                throw new IllegalStateException(String.format(
                        "Ligne '%s' : taux de TVA saisi %s %% alors que le groupe %s impose %s %%. "
                                + "Corrigez la ligne avant certification.",
                        line.getItemDesignation(), actual.stripTrailingZeros().toPlainString(),
                        line.getItem().getDefaultTaxGroup().getLabel(),
                        expected.stripTrailingZeros().toPlainString()));
            }
        }
    }

    /**
     * Construit le payload 31h — Enregistrement d'un article.
     *
     * Format §4.4 :
     *   {NOM}[LF{DESC}][TAB{TYPE},{TAX}{TR}%{MON}[TAB{PR}[*{QT}]]]
     *
     * ⚠️ MON et PR sont TOUJOURS en TTC.
     * ⚠️ Le séparateur NOM↔DESC est LF (0x0A), pas TAB.
     */
    private String buildArticleData(InvoiceLine line) {
        // NOM — Nom de l'article (64 chars max)
        String nom = escapeSpecialChars(line.getItemDesignation() != null
                ? line.getItemDesignation() : "Article");

        // DESC — Code interne (24 chars max)
        String desc = escapeSpecialChars(line.getItemCode() != null
                ? line.getItemCode() : "");

        // TYPE — LOCBIE, LOCSER, IMPBIE, IMPSER (trame annexe MCF v1.1 : IMPSER, même si le code SFE est IMPSERV)
        String type = line.getItemType() != null
                ? mcfItemTypeCode(line.getItemType()) : "LOCBIE";

        // TAX — Groupe de taxation (A-P)
        String tax = determineTaxGroup(line);

        // TR — Taux de TVA
        BigDecimal vatRate = line.getVatRate() != null ? line.getVatRate() : BigDecimal.ZERO;
        String tr = vatRate.setScale(2, RoundingMode.HALF_UP).toPlainString();

        // Quantité (1 si absente)
        BigDecimal quantity = line.getQuantity() != null ? line.getQuantity() : BigDecimal.ONE;

        // Montant TTC de la ligne : valeur stockée (calculée selon le mode de prix de la facture)
        // Hors stockage : repli sur PU HT × (1 + TVA) × quantité
        BigDecimal hundred = new BigDecimal("100");
        BigDecimal multiplier = BigDecimal.ONE.add(
                vatRate.divide(hundred, 6, RoundingMode.HALF_UP));
        BigDecimal unitPriceHT = line.getUnitPriceHT() != null
                ? line.getUnitPriceHT() : BigDecimal.ZERO;
        BigDecimal lineTTCWithSpecific = line.getLineAmountTTC() != null
                ? line.getLineAmountTTC()
                : unitPriceHT.multiply(multiplier).multiply(quantity);

        // Taxe spécifique : montant total de la ligne, transmis séparément (§31h : PR et MON sans TS)
        BigDecimal specificTax = line.getSpecificTax() != null
                ? line.getSpecificTax() : BigDecimal.ZERO;
        // PR = prix unitaire TTC hors taxe spécifique ; MON = TTC de la ligne taxe spécifique incluse
        BigDecimal lineTTCBase = lineTTCWithSpecific.subtract(specificTax);

        // PR déduit du MONTANT TTC stocké : MON et PR viennent de la même source,
        // sinon le MCF répond "E:Amount mismatch" (cas de test 2).
        BigDecimal unitPriceTTC = quantity.signum() != 0
                ? lineTTCBase.divide(quantity, 2, RoundingMode.HALF_UP)
                : lineTTCBase;

        // Formatage (MON inclut la taxe spécifique : MON = PR × QT + TS)
        String mon = formatAmount(lineTTCWithSpecific);
        String pr  = formatAmount(unitPriceTTC);
        String qte = formatAmount(quantity);

        // Assemblage
        StringBuilder sb = new StringBuilder();
        sb.append(nom);
        if (!desc.isEmpty()) {
            sb.append('\n');   // LF entre NOM et DESC
            sb.append(desc);
        }
        sb.append('\t');       // TAB avant TYPE
        sb.append(type).append(",").append(tax).append(tr).append("%").append(mon);
        sb.append('\t');       // TAB avant PR
        sb.append(pr).append("*").append(qte);

        // Taxe spécifique (§31h) : ;T{TSR},{TS} — TSR = montant par unité, TS = montant total
        if (specificTax.signum() > 0) {
            BigDecimal unitSpecificTax = quantity.signum() != 0
                    ? specificTax.divide(quantity, 2, RoundingMode.HALF_UP)
                    : specificTax;
            sb.append(";T").append(formatAmount(unitSpecificTax))
              .append(",").append(formatAmount(specificTax));
        }

        return sb.toString();
    }

    /**
     * Mappe un ItemType vers le code ITYPE de la trame MCF (annexe v1.1).
     * Le code SFE IMPSERV correspond à IMPSER dans la trame.
     */
    private String mcfItemTypeCode(com.afriklonnya.sfe.dev.backend.enums.ItemType itemType) {
        return itemType == com.afriklonnya.sfe.dev.backend.enums.ItemType.IMPSERV
                ? "IMPSER" : itemType.name();
    }

    /**
     * Détermine le groupe de taxation (A-P) pour une ligne de facture.
     */
    private String determineTaxGroup(InvoiceLine line) {
        if (line.getItem() != null && line.getItem().getDefaultTaxGroup() != null) {
            return line.getItem().getDefaultTaxGroup().getLabel();
        }
        if (line.getInvoice() != null && line.getInvoice().getTaxGroup() != null) {
            return line.getInvoice().getTaxGroup().getLabel();
        }
        return "B";
    }

    /**
     * Mappe un PaymentMode vers le code PAY du protocole.
     */
    private String mapPaymentMode(com.afriklonnya.sfe.dev.backend.enums.PaymentMode pm) {
        return switch (pm) {
            case ESPECES        -> "E";
            case CHEQUE         -> "D";
            case VIREMENT       -> "V";
            case CARTE_BANCAIRE -> "C";
            case MOBILE_MONEY   -> "M";
            case CREDIT         -> "A";
        };
    }

    // ═══════════════════════════════════════════════════════════════════════
    // UTILITAIRES
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Formate un BigDecimal : entier si valeur entière, sinon 2 décimales.
     * Exemples : 450000.00 → "450000" ; 531000.00 → "531000" ; 3.456 → "3.46"
     */
    private String formatAmount(BigDecimal value) {
        if (value == null) return "0";
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return stripped.toBigInteger().toString();
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /**
     * Échappe les caractères spéciaux selon §4.2 du protocole SECeF BF ST 1.1.
     * Normalise également les accents (é → e).
     *
     * ⚠️ L'ordre est important : "&" doit être remplacé EN PREMIER.
     */
    private String escapeSpecialChars(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized
                .replace("&", "^amp")    // DOIT être en premier
                .replace("\r", "^xa")
                .replace("\n", "^xd")
                .replace(",",  "^x2c")
                .replace("<",  "^lt")
                .replace(">",  "^gt")
                .trim();
    }
}
