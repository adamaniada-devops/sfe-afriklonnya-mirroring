package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.entities.CashMovement;
import com.afriklonnya.sfe.dev.backend.enums.CashOperationType;
import com.afriklonnya.sfe.dev.backend.services.v1.CashMovementV1Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Dépôts et retraits de numéraire (spec SFE §2.13).
 */
@RestController
@RequestMapping("/v1/cash-movements")
@RequiredArgsConstructor
@Tag(name = "Cash Movements", description = "Dépôts et retraits de numéraire (spec §2.13)")
public class CashMovementV1Controller {

    private final CashMovementV1Service cashMovementService;

    public record CashMovementCreate(UUID taxpayerId, CashOperationType operationType, BigDecimal amount,
                                     String reason, String reference) {}

    public record CashMovementResponse(UUID id, UUID taxpayerId, CashOperationType operationType,
                                       BigDecimal amount, Instant operationDate, String reason, String reference) {}

    @PostMapping
    @Operation(summary = "Enregistrer un dépôt ou un retrait de numéraire")
    @PreAuthorize("hasAuthority('SFE_CASH_MOVEMENT_CREATE')")
    public ResponseEntity<CashMovementResponse> create(@RequestBody CashMovementCreate body) {
        CashMovement saved = cashMovementService.record(body.taxpayerId(), body.operationType(),
                body.amount(), body.reason(), body.reference());
        return ResponseEntity.ok(toResponse(saved));
    }

    @GetMapping("/taxpayer/{taxpayerId}")
    @Operation(summary = "Lister les dépôts et retraits d'un contribuable")
    @PreAuthorize("hasAuthority('SFE_CASH_MOVEMENT_VIEW')")
    public ResponseEntity<List<CashMovementResponse>> listByTaxpayer(@PathVariable UUID taxpayerId) {
        return ResponseEntity.ok(cashMovementService.listByTaxpayer(taxpayerId).stream()
                .map(this::toResponse).toList());
    }

    private CashMovementResponse toResponse(CashMovement m) {
        return new CashMovementResponse(m.getId(), m.getTaxpayer().getId(), m.getOperationType(),
                m.getAmount(), m.getOperationDate(), m.getReason(), m.getReference());
    }
}
