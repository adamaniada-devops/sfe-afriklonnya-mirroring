package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportPdfService;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rendu PDF d'un rapport Z et d'un rapport A avec les nouveaux champs (spec §4.3 h, l ; §5.1). */
class ReportPdfSmokeTest {

    @Test
    void rapportZ_etA_sontRendusEnPdf() throws Exception {
        ReportPdfService service = new ReportPdfService();
        ReportDataDTO.CompanyInfo company = ReportDataDTO.CompanyInfo.builder()
                .name("Entreprise")
                .logoDataUri(sampleLogo())
                .build();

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
                .company(company)
                .xzContent(xz).build();

        ReportDataDTO.AContent a = ReportDataDTO.AContent.builder().lines(List.of(
                ReportDataDTO.ALine.builder().itemCode("ART-1").itemDesignation("Eau")
                        .itemType("LOCBIE").unitPriceHT("100,00 FCFA").taxRate("18 %")
                        .quantitySold("3").quantityReturned("0").stockQuantity("7")
                        .collectedAmount("354,00 FCFA").build())).build();
        ReportDataDTO aReport = ReportDataDTO.builder().reportType("A").reportLabel("A-Report")
                .sequenceNumber(1).generatedAt("02/11/2026 10:00:00")
                .periodStart("01/11/2026 00:00").periodEnd("02/11/2026 10:00")
                .company(company)
                .aContent(a).build();

        byte[] standardZ = service.generatePdf(z);
        z.setTemplate(PdfTemplate.COMPACT);
        byte[] compactZ = service.generatePdf(z);
        z.setTemplate(PdfTemplate.MODERN);
        byte[] modernZ = service.generatePdf(z);
        assertTrue(standardZ.length > 0, "PDF Z standard vide");
        assertTrue(compactZ.length > 0, "PDF Z compact vide");
        assertTrue(modernZ.length > 0, "PDF Z moderne vide");
        assertNotEquals(standardZ.length, compactZ.length, "Les modèles doivent produire des mises en page distinctes");
        assertTrue(service.generatePdf(aReport).length > 0, "PDF A vide");
    }

    private String sampleLogo() throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
    }
}
