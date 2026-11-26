package com.afriklonnya.sfe.dev.backend.dtos;

import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class ReportDTO {

    // ===================== REQUÊTE DE GÉNÉRATION =====================

    /**
     * Requête de génération d'un rapport X.
     *
     * <p>Le rapport X peut être :</p>
     * <ul>
     *   <li><b>quotidien</b> ({@code periodic = false}) : les champs
     *       {@code periodStart} et {@code periodEnd} sont <b>ignorés</b>,
     *       la période est calculée automatiquement depuis le dernier Z
     *       jusqu'à maintenant.</li>
     *   <li><b>périodique</b> ({@code periodic = true}) : les champs
     *       {@code periodStart} et {@code periodEnd} sont
     *       <b>obligatoires</b> et validés par le service.</li>
     * </ul>
     *
     * <p>La validation conditionnelle est volontairement faite côté service
     * ({@code ReportService.generateXReport}) et non via {@code @NotNull},
     * pour ne pas casser le cas du X quotidien qui n'envoie aucune date.</p>
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportGenerateRequest {
        private LocalDateTime periodStart;
        private LocalDateTime periodEnd;

        /** true = X périodique, false = X quotidien (depuis dernier Z). */
        private boolean periodic;
    }

    // ===================== RÉPONSE =====================

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportResponse extends AbstractAuditingDTO {
        private UUID id;
        private UUID taxpayerId;
        private String reportType; // "X_DAILY", "X_PERIODIC", "Z", "A"
        private PdfTemplate reportPdfTemplate;
        private String pdfBrandColor;
        private String pdfFooter;
        private String taxpayerName;
        private String ifu;
        private String isf;
        private LocalDateTime generatedAt;
        private LocalDateTime periodStart;
        private LocalDateTime periodEnd;
        private Integer sequenceNumber; // pour Z ou A
        private Object content; // sera soit ReportXZContent soit ReportAContent
    }

    // ===================== CONTENU X / Z =====================

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportXZContent {
        private String taxpayerName;
        private String ifu;
        private String isf;
        private BigDecimal totalAmount;
        private BigDecimal totalTaxable;
        private BigDecimal totalTax;
        private Map<String, InvoiceTypeSummary> byInvoiceType;
        private Map<String, TaxGroupSummary> byTaxGroup;
        // Spec §4.3 h : ventilation des groupes de taxation par type de facture (type → groupe → synthèse)
        private Map<String, Map<String, TaxGroupSummary>> byInvoiceTypeAndTaxGroup;
        private Map<String, Long> countByInvoiceType;
        private Map<String, BigDecimal> byPaymentMode;
        private BigDecimal totalDiscounts;
        private BigDecimal otherAdjustments;
        private Long incompleteSalesCount;

        @Getter
        @Setter
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class InvoiceTypeSummary {
            private BigDecimal totalAmount;
            private BigDecimal taxableAmount;
            private BigDecimal taxAmount;
        }

        @Getter
        @Setter
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class TaxGroupSummary {
            private String label;
            private BigDecimal totalAmount;
            private BigDecimal taxableAmount;
            private BigDecimal taxAmount;
        }
    }

    // ===================== CONTENU A =====================

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportAContent {
        private String taxpayerName;
        private String ifu;
        private String isf;
        private List<ALine> lines;

        @Getter
        @Setter
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class ALine {
            private String itemCode;
            private String itemDesignation;
            private BigDecimal unitPriceHT;
            private BigDecimal taxRate;
            private BigDecimal quantitySold;
            private BigDecimal quantityReturned;
            private BigDecimal stockQuantity;
            // Spec §5.1 : catégorie (type d'article) et montant collecté par article
            private String itemType;
            private BigDecimal collectedAmountTTC;
        }
    }
}
