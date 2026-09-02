package com.afriklonnya.sfe.dev.backend.dtos.pdf;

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

    // ===================== SOUS-DTO EXISTANTS =====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanyInfo {
        private String name;
        private String pointVente;
        private String ifu;
        private String adresse;
        private String operateur;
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
