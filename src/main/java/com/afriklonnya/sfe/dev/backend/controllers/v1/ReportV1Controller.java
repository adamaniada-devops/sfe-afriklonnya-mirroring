package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.services.v1.ReportService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportPdfMapperService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.ReportPdfService;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "Génération des rapports X, Z, A (conformité DGI)")
public class ReportV1Controller {

    private final ReportService reportService;
    private final ReportPdfMapperService reportPdfMapperService;
    private final ReportPdfService reportPdfService;
    private final UserUtils userUtils;

    // ===================== GÉNÉRATION =====================

    @PostMapping("/x")
    @Operation(summary = "Générer un rapport X (quotidien ou périodique)")
    @PreAuthorize("hasAuthority('SFE_REPORT_GENERATE')")
    public ResponseEntity<ReportResponse> generateXReport(@Valid @RequestBody ReportGenerateRequest request) {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        ReportResponse response = reportService.generateXReport(taxpayerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/z")
    @Operation(summary = "Générer un rapport Z (clôture journalière)")
    @PreAuthorize("hasAuthority('SFE_REPORT_GENERATE')")
    public ResponseEntity<ReportResponse> generateZReport() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        ReportResponse response = reportService.generateZReport(taxpayerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/m")
    @Operation(summary = "Générer une clôture mensuelle (rapport M)")
    @PreAuthorize("hasAuthority('SFE_REPORT_GENERATE')")
    public ResponseEntity<ReportResponse> generateMonthlyReport() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.generateMonthlyReport(taxpayerId));
    }

    @PostMapping("/y")
    @Operation(summary = "Générer une clôture annuelle (rapport Y)")
    @PreAuthorize("hasAuthority('SFE_REPORT_GENERATE')")
    public ResponseEntity<ReportResponse> generateYearlyReport() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.generateYearlyReport(taxpayerId));
    }

    @PostMapping("/a")
    @Operation(summary = "Générer un rapport A (détail des articles)")
    @PreAuthorize("hasAuthority('SFE_REPORT_GENERATE')")
    public ResponseEntity<ReportResponse> generateAReport() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        ReportResponse response = reportService.generateAReport(taxpayerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // ===================== CONSULTATION =====================

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un rapport par son ID")
    @PreAuthorize("hasAuthority('SFE_REPORT_VIEW')")
    public ResponseEntity<ReportResponse> getReport(@PathVariable UUID id) {
        ReportResponse response = reportService.getReportById(id);
        return ResponseEntity.ok(response);
    }

    // ===================== GÉNÉRATION PDF =====================

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Télécharger le PDF d'un rapport (X, Z ou A)")
    @PreAuthorize("hasAuthority('SFE_REPORT_VIEW')")
    public ResponseEntity<byte[]> downloadReportPdf(@PathVariable UUID id) throws Exception {

        // 1. Mapping : récupère le rapport (avec contrôle d'appartenance au taxpayer)
        //    et le transforme en DTO prêt pour le rendu PDF.
        ReportDataDTO data = reportPdfMapperService.buildReportData(id);

        // 2. Génération du PDF
        byte[] pdfBytes = reportPdfService.generatePdf(data);

        // 3. En-têtes de la réponse
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);

        String filename = "rapport_"
                + data.getReportType()
                + (data.getSequenceNumber() != null ? "_" + data.getSequenceNumber() : "")
                + ".pdf";

        headers.setContentDisposition(
                ContentDisposition.inline().filename(filename).build()
        );

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
