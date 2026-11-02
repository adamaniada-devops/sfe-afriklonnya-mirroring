package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.services.v1.InventoryReportV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.InventoryReportV1Service.InventoryReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Rapport d'inventaire indépendant (spec SFE §2.20).
 */
@RestController
@RequestMapping("/v1/inventory-reports")
@RequiredArgsConstructor
@Tag(name = "Inventory Reports", description = "Rapport d'inventaire indépendant (spec §2.20)")
public class InventoryReportV1Controller {

    private final InventoryReportV1Service inventoryReportService;

    @GetMapping
    @Operation(summary = "Générer le rapport d'inventaire d'un contribuable sur une période")
    @PreAuthorize("hasAuthority('SFE_INVENTORY_REPORT_VIEW')")
    public ResponseEntity<InventoryReport> generate(
            @RequestParam UUID taxpayerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(inventoryReportService.generate(taxpayerId, from, to));
    }
}
