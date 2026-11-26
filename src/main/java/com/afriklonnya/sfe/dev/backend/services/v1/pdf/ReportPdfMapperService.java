/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:51:31
 * @LastEditTime: 2026-10-01 12:51:32
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportResponse;
import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportAContent;
import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.ReportXZContent;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO.*;
import com.afriklonnya.sfe.dev.backend.services.v1.ReportService;
import com.afriklonnya.sfe.dev.backend.services.v1.TaxpayerLogoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Mapper Report → ReportDataDTO (formaté pour le PDF).
 * Réutilise ReportService.getReportById pour bénéficier du contrôle d'accès.
 */
@Service
@RequiredArgsConstructor
public class ReportPdfMapperService {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final ReportService reportService;
    private final TaxpayerLogoService taxpayerLogoService;

    @Transactional(readOnly = true)
    public ReportDataDTO buildReportData(UUID reportId) {
        ReportResponse report = reportService.getReportById(reportId);

        // --- En-tête ---
        CompanyInfo company = CompanyInfo.builder()
                .name(report.getTaxpayerName())
                .brandColor(report.getPdfBrandColor())
                .pdfFooter(report.getPdfFooter())
                .logoDataUri(taxpayerLogoService.getDataUri(report.getTaxpayerId()))
                .ifu(report.getIfu())
                .isf(report.getIsf())
                .adresse("")      // à enrichir si vous injectez TaxpayerRepository
                .pointVente("")
                .regimeImposition("")
                .build();

        String label = resolveLabel(report.getReportType(), report.getSequenceNumber());

        ReportDataDTO.ReportDataDTOBuilder builder = ReportDataDTO.builder()
                .template(report.getReportPdfTemplate())
                .reportType(report.getReportType())
                .reportLabel(label)
                .sequenceNumber(report.getSequenceNumber())
                .generatedAt(formatDate(report.getGeneratedAt()))
                .periodStart(formatDate(report.getPeriodStart()))
                .periodEnd(formatDate(report.getPeriodEnd()))
                .company(company)
                .security(null); // pas de sécurité sur les rapports X/Z/A

        // --- Contenu ---
        Object content = report.getContent();
        if (content instanceof ReportXZContent xz) {
            builder.xzContent(mapXZ(xz));
        } else if (content instanceof ReportAContent a) {
            builder.aContent(mapA(a));
        }

        return builder.build();
    }

    // ===================== HELPERS =====================

    private XZContent mapXZ(ReportXZContent src) {
        List<InvoiceTypeRow> typeRows = src.getByInvoiceType() == null ? List.of() :
                src.getByInvoiceType().entrySet().stream()
                        .map(e -> InvoiceTypeRow.builder()
                                .code(e.getKey())
                                .label(e.getKey())
                                .count(src.getCountByInvoiceType() != null
                                        ? src.getCountByInvoiceType().getOrDefault(e.getKey(), 0L) : 0L)
                                .totalAmount(formatAmount(e.getValue().getTotalAmount()))
                                .taxableAmount(formatAmount(e.getValue().getTaxableAmount()))
                                .taxAmount(formatAmount(e.getValue().getTaxAmount()))
                                .build())
                        .collect(Collectors.toList());

        List<TaxGroupRow> taxRows = src.getByTaxGroup() == null ? List.of() :
                src.getByTaxGroup().values().stream()
                        .map(t -> TaxGroupRow.builder()
                                .label(t.getLabel())
                                .totalAmount(formatAmount(t.getTotalAmount()))
                                .taxableAmount(formatAmount(t.getTaxableAmount()))
                                .taxAmount(formatAmount(t.getTaxAmount()))
                                .build())
                        .collect(Collectors.toList());

        List<PaymentModeRow> payRows = src.getByPaymentMode() == null ? List.of() :
                src.getByPaymentMode().entrySet().stream()
                        .map(e -> PaymentModeRow.builder()
                                .mode(e.getKey())
                                .amount(formatAmount(e.getValue()))
                                .build())
                        .collect(Collectors.toList());

        List<TypeGroupRow> typeGroupRows = new ArrayList<>();
        if (src.getByInvoiceTypeAndTaxGroup() != null) {
            src.getByInvoiceTypeAndTaxGroup().forEach((type, groups) ->
                    groups.values().forEach(g -> typeGroupRows.add(TypeGroupRow.builder()
                            .type(type)
                            .group(g.getLabel())
                            .totalAmount(formatAmount(g.getTotalAmount()))
                            .taxableAmount(formatAmount(g.getTaxableAmount()))
                            .taxAmount(formatAmount(g.getTaxAmount()))
                            .build())));
        }

        return XZContent.builder()
                .otherAdjustments(formatAmount(src.getOtherAdjustments()))
                .byTypeAndTaxGroup(typeGroupRows)
                .totalAmount(formatAmount(src.getTotalAmount()))
                .totalTaxable(formatAmount(src.getTotalTaxable()))
                .totalTax(formatAmount(src.getTotalTax()))
                .totalDiscounts(formatAmount(src.getTotalDiscounts()))
                .otherAdjustments(formatAmount(src.getOtherAdjustments()))
                .incompleteSalesCount(src.getIncompleteSalesCount())
                .byInvoiceType(typeRows)
                .byTaxGroup(taxRows)
                .byPaymentMode(payRows)
                .build();
    }

    private AContent mapA(ReportAContent src) {
        List<ALine> lines = new ArrayList<>();
        if (src.getLines() != null) {
            for (ReportAContent.ALine l : src.getLines()) {
                lines.add(ALine.builder()
                        .itemCode(l.getItemCode())
                        .itemDesignation(l.getItemDesignation())
                        .unitPriceHT(formatAmount(l.getUnitPriceHT()) + " FCFA")
                        .taxRate(formatPercent(l.getTaxRate()))
                        .quantitySold(formatQty(l.getQuantitySold()))
                        .quantityReturned(formatQty(l.getQuantityReturned()))
                        .stockQuantity(formatQty(l.getStockQuantity()))
                        .itemType(l.getItemType())
                        .collectedAmount(formatAmount(l.getCollectedAmountTTC()) + " FCFA")
                        .build());
            }
        }
        return AContent.builder().lines(lines).build();
    }

    private String resolveLabel(String type, Integer seq) {
        if (type == null) return "RAPPORT";
        return switch (type) {
            case "X_DAILY"     -> "RAPPORT X QUOTIDIEN";
            case "X_PERIODIC"  -> "RAPPORT X PÉRIODIQUE";
            case "Z"           -> "RAPPORT Z (CLÔTURE JOURNALIÈRE)"
                                  + (seq != null ? " N° " + seq : "");
            case "M"           -> "CLÔTURE MENSUELLE" + (seq != null ? " N° " + seq : "");
            case "Y"           -> "CLÔTURE ANNUELLE" + (seq != null ? " N° " + seq : "");
            case "A"           -> "RAPPORT A (DÉTAIL DES ARTICLES)"
                                  + (seq != null ? " N° " + seq : "");
            default            -> "RAPPORT " + type;
        };
    }

    private String formatDate(LocalDateTime dt) {
        return dt == null ? "-" : dt.format(DATE_FMT);
    }

    private String formatAmount(BigDecimal amount) {
        if (amount == null) return "0,00";
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return nf.format(amount);
    }

    private String formatPercent(BigDecimal rate) {
        if (rate == null) return "0 %";
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
        nf.setMaximumFractionDigits(2);
        return nf.format(rate) + " %";
    }

    private String formatQty(BigDecimal qty) {
        if (qty == null) return "0";
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.FRENCH);
        nf.setMaximumFractionDigits(3);
        return nf.format(qty);
    }
}
