/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:50:35
 * @LastEditTime: 2026-10-01 12:50:49
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.dtos.pdf;

import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO de données destiné à la génération PDF des rapports X / Z / A.
 * Structure calquée sur InvoiceDataDTO : tout est déjà formaté (String)
 * pour que le service PDF n'ait aucune logique métier.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportDataDTO {

    private PdfTemplate template;
    // ============ EN-TÊTE GÉNÉRAL ============
    private String reportType;      // "X_DAILY", "X_PERIODIC", "Z", "A"
    private String reportLabel;     // Libellé prêt à afficher
    private Integer sequenceNumber; // N° de séquence (Z / A)
    private String generatedAt;     // dd/MM/yyyy HH:mm:ss
    private String periodStart;
    private String periodEnd;

    private CompanyInfo company;

    // ============ SÉCURITÉ ============
    private SecurityInfo security;

    // ============ CONTENU X / Z ============
    private XZContent xzContent;

    // ============ CONTENU A ============
    private AContent aContent;

    // ===================== SOUS-DTO =====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanyInfo {
        private String name;
        private String brandColor;
        private String pdfFooter;
        private String logoDataUri;
        private String ifu;
        private String isf;
        private String adresse;
        private String pointVente;
        private String regimeImposition;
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

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class XZContent {
        private String totalAmount;
        private String totalTaxable;
        private String totalTax;
        private String totalDiscounts;
        private String otherAdjustments;
        private Long incompleteSalesCount;
        private List<InvoiceTypeRow> byInvoiceType;
        private List<TaxGroupRow> byTaxGroup;
        private List<PaymentModeRow> byPaymentMode;
        private List<TypeGroupRow> byTypeAndTaxGroup;   // §4.3 h : type × groupe
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceTypeRow {
        private String code;
        private String label;
        private String totalAmount;
        private String taxableAmount;
        private String taxAmount;
        private Long count;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxGroupRow {
        private String label;
        private String totalAmount;
        private String taxableAmount;
        private String taxAmount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentModeRow {
        private String mode;
        private String amount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TypeGroupRow {
        private String type;
        private String group;
        private String totalAmount;
        private String taxableAmount;
        private String taxAmount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AContent {
        private List<ALine> lines;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ALine {
        private String itemCode;
        private String itemDesignation;
        private String unitPriceHT;
        private String taxRate;
        private String quantitySold;
        private String quantityReturned;
        private String stockQuantity;
        private String itemType;          // §5.1 catégorie
        private String collectedAmount;   // §5.1 montant collecté TTC
    }
}
