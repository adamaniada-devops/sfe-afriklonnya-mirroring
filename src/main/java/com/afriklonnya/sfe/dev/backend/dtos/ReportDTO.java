package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotNull;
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

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportGenerateRequest {
        @NotNull(message = "La date de début est obligatoire")
        private LocalDateTime periodStart;

        @NotNull(message = "La date de fin est obligatoire")
        private LocalDateTime periodEnd;

        private boolean periodic; // true = X périodique, false = X quotidien (depuis dernier Z)
    }

    // ===================== RÉPONSE =====================

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportResponse extends AbstractAuditingDTO {
        private UUID id;
        private String reportType; // "X_DAILY", "X_PERIODIC", "Z", "A"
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
        }
    }
}
