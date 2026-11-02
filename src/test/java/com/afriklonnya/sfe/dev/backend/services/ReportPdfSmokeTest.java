package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportPdfService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rendu PDF d'un rapport Z et d'un rapport A avec les nouveaux champs (spec §4.3 h, l ; §5.1). */
class ReportPdfSmokeTest {

    @Test
    void rapportZ_etA_sontRendusEnPdf() throws Exception {
        ReportPdfService service = new ReportPdfService();

        ReportDataDTO.XZContent xz = ReportDataDTO.XZContent.builder()
                .totalAmount("2 124,00").totalTaxable("1 800,00").totalTax("324,00")
                .totalDiscounts("200,00").otherAdjustments("590,00")
                .byTypeAndTaxGroup(List.of(ReportDataDTO.TypeGroupRow.builder()
                        .type("FV").group("B").totalAmount("2 124,00")
                        .taxableAmount("1 800,00").taxAmount("324,00").build()))
                .build();
        ReportDataDTO z = ReportDataDTO.builder().reportType("Z").reportLabel("Z-Report")
                .sequenceNumber(1).generatedAt("02/11/2026 10:00:00")
                .periodStart("02/11/2026 00:00").periodEnd("02/11/2026 10:00")
                .xzContent(xz).build();

        ReportDataDTO.AContent a = ReportDataDTO.AContent.builder().lines(List.of(
                ReportDataDTO.ALine.builder().itemCode("ART-1").itemDesignation("Eau")
                        .itemType("LOCBIE").unitPriceHT("100,00 FCFA").taxRate("18 %")
                        .quantitySold("3").quantityReturned("0").stockQuantity("7")
                        .collectedAmount("354,00 FCFA").build())).build();
        ReportDataDTO aReport = ReportDataDTO.builder().reportType("A").reportLabel("A-Report")
                .sequenceNumber(1).generatedAt("02/11/2026 10:00:00")
                .periodStart("01/11/2026 00:00").periodEnd("02/11/2026 10:00")
                .aContent(a).build();

        assertTrue(service.generatePdf(z).length > 0, "PDF Z vide");
        assertTrue(service.generatePdf(aReport).length > 0, "PDF A vide");
    }
}
