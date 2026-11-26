package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoicePdfService;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvoicePdfTemplateSmokeTest {

    @Test
    void lesModelesStandardEtCompactProduisentDesFacturesPdf() throws Exception {
        InvoicePdfService service = new InvoicePdfService();
        InvoiceDataDTO data = InvoiceDataDTO.builder()
                .template(PdfTemplate.STANDARD)
                .company(InvoiceDataDTO.CompanyInfo.builder().name("Entreprise").logoDataUri(sampleLogo()).build())
                .client(InvoiceDataDTO.ClientInfo.builder().nom("Client").build())
                .items(List.of())
                .security(InvoiceDataDTO.SecurityInfo.builder().qrCodeUrl("https://example.com").build())
                .build();

        byte[] standard = service.generatePdf(data);
        data.setTemplate(PdfTemplate.COMPACT);
        byte[] compact = service.generatePdf(data);
        data.setTemplate(PdfTemplate.MODERN);
        data.getCompany().setBrandColor("#0B6B63");
        data.getCompany().setPdfFooter("Exemple de pied de page");
        byte[] modern = service.generatePdf(data);

        assertTrue(standard.length > 0, "PDF standard vide");
        assertTrue(compact.length > 0, "PDF compact vide");
        assertTrue(modern.length > 0, "PDF moderne vide");
        assertNotEquals(standard.length, compact.length, "Les modèles doivent produire des mises en page distinctes");
    }

    private String sampleLogo() throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
    }
}
