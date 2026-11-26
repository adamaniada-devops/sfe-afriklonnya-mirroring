/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:57:54
 * @LastEditTime: 2026-10-01 13:18:00
 * @LastEditors: NIADA Adama
 * @Description: 
 */
/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:54:40
 * @LastEditTime: 2026-10-01 13:00:00
 * @LastEditors: NIADA Adama
 * @Description: Controller unifié pour la génération des PDF publics
 *               (facture certifiée + rapports X / Z / A).
 */
package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoicePdfService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportDataService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportPdfService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.data.InvoiceDataService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Controller public unifié regroupant la génération PDF :
 * <ul>
 *   <li>Facture certifiée (données de démo) : {@code /v1/public/facture-certifiee}</li>
 *   <li>Rapports X / Z / A (données de démo) : {@code /v1/public/rapports/{x|z|a}}</li>
 * </ul>
 *
 * <p>Tous les endpoints renvoient un flux PDF directement affichable dans le navigateur
 * ({@code Content-Disposition: inline}).</p>
 */
@RestController
@RequestMapping("/v1/public")
@RequiredArgsConstructor
@Tag(name = "Public PDF", description = "Génération PDF publique (démo) : facture et rapports X/Z/A")
public class PdfV1Controller {

    // ---------- Facture ----------
    private final InvoiceDataService invoiceDataService;
    private final InvoicePdfService  invoicePdfService;

    // ---------- Rapports ----------
    private final ReportDataService reportDataService;
    private final ReportPdfService  reportPdfService;

    // ==================================================================
    // ======================== FACTURE CERTIFIÉE =======================
    // ==================================================================

    @GetMapping(value = "/facture-certifiee", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Générer le PDF de démonstration d'une facture certifiée")
    public ResponseEntity<byte[]> generateCertifiedInvoicePdf(
            @RequestParam(defaultValue = "STANDARD") PdfTemplate template,
            @RequestParam(required = false) String brandColor,
            @RequestParam(required = false) String footer) throws Exception {
        InvoiceDataDTO invoiceData = invoiceDataService.getInvoiceData("4/2024");
        applyPreviewOptions(invoiceData, template, brandColor, footer);
        byte[] pdfBytes = invoicePdfService.generatePdf(invoiceData);
        return pdfResponse("facture_certifiee.pdf", pdfBytes);
    }

    // ==================================================================
    // ======================== RAPPORTS X/Z/A ==========================
    // ==================================================================

    @GetMapping(value = "/rapports/x", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Générer le PDF de démonstration d'un rapport X")
    public ResponseEntity<byte[]> downloadXReport(
            @RequestParam(defaultValue = "STANDARD") PdfTemplate template,
            @RequestParam(required = false) String brandColor,
            @RequestParam(required = false) String footer) throws Exception {
        ReportDataDTO data = reportDataService.getXReportData("demo");
        applyPreviewOptions(data, template, brandColor, footer);
        return pdfResponse("rapport_X_demo.pdf", reportPdfService.generatePdf(data));
    }

    @GetMapping(value = "/rapports/z", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Générer le PDF de démonstration d'un rapport Z")
    public ResponseEntity<byte[]> downloadZReport(
            @RequestParam(defaultValue = "STANDARD") PdfTemplate template,
            @RequestParam(required = false) String brandColor,
            @RequestParam(required = false) String footer) throws Exception {
        ReportDataDTO data = reportDataService.getZReportData("demo");
        applyPreviewOptions(data, template, brandColor, footer);
        return pdfResponse("rapport_Z_demo.pdf", reportPdfService.generatePdf(data));
    }

    @GetMapping(value = "/rapports/a", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Générer le PDF de démonstration d'un rapport A")
    public ResponseEntity<byte[]> downloadAReport(
            @RequestParam(defaultValue = "STANDARD") PdfTemplate template,
            @RequestParam(required = false) String brandColor,
            @RequestParam(required = false) String footer) throws Exception {
        ReportDataDTO data = reportDataService.getAReportData("demo");
        applyPreviewOptions(data, template, brandColor, footer);
        return pdfResponse("rapport_A_demo.pdf", reportPdfService.generatePdf(data));
    }

    // ==================================================================
    // ============================ HELPER ==============================
    // ==================================================================

    /**
     * Construit la réponse HTTP standard pour un flux PDF affiché inline.
     *
     * @param filename nom du fichier proposé au navigateur
     * @param bytes    contenu binaire du PDF
     * @return réponse 200 OK avec en-têtes PDF appropriés
     */
    private ResponseEntity<byte[]> pdfResponse(String filename, byte[] bytes) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.inline().filename(filename).build()
        );
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    private void applyPreviewOptions(InvoiceDataDTO data, PdfTemplate template, String brandColor, String footer) {
        data.setTemplate(template);
        data.getCompany().setBrandColor(validateBrandColor(brandColor));
        data.getCompany().setPdfFooter(validateFooter(footer));
    }

    private void applyPreviewOptions(ReportDataDTO data, PdfTemplate template, String brandColor, String footer) {
        data.setTemplate(template);
        data.getCompany().setBrandColor(validateBrandColor(brandColor));
        data.getCompany().setPdfFooter(validateFooter(footer));
    }

    private String validateBrandColor(String color) {
        if (color == null || color.isBlank()) return null;
        if (!color.matches("^#[0-9A-Fa-f]{6}$")) {
            throw new IllegalArgumentException("La couleur d'aperçu doit être au format #RRGGBB.");
        }
        return color;
    }

    private String validateFooter(String footer) {
        if (footer != null && footer.length() > 250) {
            throw new IllegalArgumentException("Le pied de page d'aperçu ne peut pas dépasser 250 caractères.");
        }
        return footer;
    }
}
