package com.afriklonnya.sfe.dev.backend.dtos.pdf;

import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceDataDTO {

    private PdfTemplate template;
    private CompanyInfo company;
    private ClientInfo client;
    private List<InvoiceItem> items;
    private String totalTTC;
    private String invoiceNumber;
    private SecurityInfo security;
    private String regimeImposition;
    private String comptesBancaires;

    // ==================== NOUVEAUX CHAMPS POUR LES MENTIONS LÉGALES ====================
    private boolean duplicate;                         // true si DUPLICATA
    private String invoiceTypeCode;                    // "FV", "FA", "EV", "ET", "EA"
    private boolean isAvoir;                           // true si FA ou EA
    private String avoirNatureLabel;                  // "Correction", "Annulation", "Avoir - reprise", "Remise, ristourne, rabais"
    private boolean isExportation;                    // true si EV, ET, EA
    private boolean isAcompte;                        // true si FT, ET
    private BigDecimal timbreQuittance;               // Montant du timbre (si paiement en espèces)
    private String totalAmountInWords;                // Total TTC en lettres (spec §3.t)
    private String serviceImpots;                     // Service des impôts de rattachement, configurable (spec §2.34, §3.l)
    private String issueDateTime;                     // Date/heure d'établissement dd/MM/yyyy HH:mm (spec §3.w)
    private String psvbLabel;                         // "PRECOMPTE PSVB (x %) : montant" si applicable (spec §6.10)
    private List<String> paymentLines;                // Modes de paiement (spec §3.u)
    private List<GroupLine> groupSummaries;           // Synthèse par groupe de taxation (spec §3.o à §3.q)

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupLine {
        private String group;     // Étiquette du groupe de taxation (A à P)
        private String rate;      // Taux appliqué, ex. « 18 % »
        private String salesHT;   // Total des ventes HT du groupe
        private String taxable;   // Montant taxable (HT + taxe spécifique)
        private String tax;       // Montant de l'impôt du groupe
    }

    // ===================== SOUS-DTO EXISTANTS =====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanyInfo {
        private String name;
        private String brandColor;
        private String pdfFooter;
        private String logoDataUri;
        private String pointVente;
        private String ifu;
        private String adresse;
        private String operateur;
        private String cadastre;   // Adresse cadastrale du PDV « SSSS LLL PPPP » (spec §3.c)
        private String contact;    // Téléphone / email de l'entreprise (spec §3.d)
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientInfo {
        private String type;
        private String nom;
        private String ifu;
        private String rccm;
        private String adresse;
        private String contact;
        private String typeClientLibelle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceItem {
        private int numero;
        private String designation;
        private String prixUnitaire;
        private int quantite;
        private String quantiteLabel; // Quantité formatée, jusqu'à 3 décimales (spec §6.1)
        private String montant;
        private String itemTypeCode; // [LOCBIE], [LOCSER], [IMPBIE], [IMPSER] pour affichage
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SecurityInfo {
        private String codeSecef;
        private String nim;
        private String compteurs;
        private String heure;
        private String isf;
        private String qrCodeUrl;
    }
}
