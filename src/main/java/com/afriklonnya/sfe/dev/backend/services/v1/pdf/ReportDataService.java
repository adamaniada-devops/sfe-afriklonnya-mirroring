/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:53:26
 * @LastEditTime: 2026-10-01 12:53:39
 * @LastEditors: NIADA Adama
 * @Description: 
 */
package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO.*;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Données de démonstration pour tester l'affichage PDF
 * sans passer par la base (endpoint public).
 */
@Service
public class ReportDataService {

    public ReportDataDTO getXReportData(String reportId) {
        return baseBuilder("X_DAILY", "RAPPORT X QUOTIDIEN", null)
                .xzContent(XZContent.builder()
                        .totalAmount("FCFA 1.250.000,00")
                        .totalTaxable("FCFA 1.050.000,00")
                        .totalTax("FCFA 200.000,00")
                        .totalDiscounts("FCFA 5.000,00")
                        .otherAdjustments("FCFA 0,00")
                        .incompleteSalesCount(2L)
                        .byInvoiceType(List.of(
                                InvoiceTypeRow.builder().code("FV").label("Facture de vente")
                                        .count(10L).totalAmount("800.000,00").taxableAmount("670.000,00").taxAmount("130.000,00").build(),
                                InvoiceTypeRow.builder().code("FA").label("Facture d'avoir")
                                        .count(2L).totalAmount("-50.000,00").taxableAmount("-42.000,00").taxAmount("-8.000,00").build()))
                        .byTaxGroup(List.of(
                                TaxGroupRow.builder().label("TVA 18%").totalAmount("900.000,00").taxableAmount("762.000,00").taxAmount("138.000,00").build(),
                                TaxGroupRow.builder().label("TVA 0%").totalAmount("350.000,00").taxableAmount("350.000,00").taxAmount("0,00").build()))
                        .byPaymentMode(List.of(
                                PaymentModeRow.builder().mode("ESPECES").amount("500.000,00").build(),
                                PaymentModeRow.builder().mode("MOBILE_MONEY").amount("450.000,00").build(),
                                PaymentModeRow.builder().mode("VIREMENT").amount("300.000,00").build()))
                        .build())
                .build();
    }

    public ReportDataDTO getZReportData(String reportId) {
        ReportDataDTO x = getXReportData(reportId);
        x.setReportType("Z");
        x.setReportLabel("RAPPORT Z (CLÔTURE JOURNALIÈRE) N° 42");
        x.setSequenceNumber(42);
        return x;
    }

    public ReportDataDTO getAReportData(String reportId) {
        return baseBuilder("A", "RAPPORT A (DÉTAIL DES ARTICLES) N° 42", 42)
                .aContent(AContent.builder()
                        .lines(List.of(
                                ALine.builder().itemCode("ART001").itemDesignation("MILK 1L")
                                        .unitPriceHT("1.000,00 FCFA").taxRate("18 %")
                                        .quantitySold("25").quantityReturned("1").stockQuantity("150").build(),
                                ALine.builder().itemCode("ART002").itemDesignation("PAIN")
                                        .unitPriceHT("500,00 FCFA").taxRate("0 %")
                                        .quantitySold("80").quantityReturned("3").stockQuantity("40").build(),
                                ALine.builder().itemCode("ART003").itemDesignation("SUCRE 1KG")
                                        .unitPriceHT("800,00 FCFA").taxRate("18 %")
                                        .quantitySold("12").quantityReturned("0").stockQuantity("75").build()))
                        .build())
                .build();
    }

    // ---------- helper ----------
    private ReportDataDTO.ReportDataDTOBuilder baseBuilder(String type, String label, Integer seq) {
        return ReportDataDTO.builder()
                .reportType(type)
                .reportLabel(label)
                .sequenceNumber(seq)
                .generatedAt("01/10/2026 14:30:00")
                .periodStart("01/10/2026 00:00:00")
                .periodEnd("01/10/2026 14:30:00")
                .company(CompanyInfo.builder()
                        .name("Afrik Lonnya SA")
                        .ifu("99999801D")
                        .isf("EL01999914")
                        .adresse("Ouagadougou, Quartier Koulouba")
                        .pointVente("Centre Ville 01")
                        .regimeImposition("Régime Réel Normal")
                        .build());
    }
}
