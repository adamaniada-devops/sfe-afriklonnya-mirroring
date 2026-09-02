package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ReportDTO.*;
import com.afriklonnya.sfe.dev.backend.services.v1.ReportService;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
    private final UserUtils userUtils;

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

    // Optionnel : Récupérer un rapport par son ID (à développer)
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un rapport par son ID")
    @PreAuthorize("hasAuthority('SFE_REPORT_VIEW')")
    public ResponseEntity<ReportResponse> getReport(@PathVariable UUID id) {
        // TODO: implémenter la consultation
        throw new UnsupportedOperationException("Consultation de rapport non encore implémentée.");
    }
}
