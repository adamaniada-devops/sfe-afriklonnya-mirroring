package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.StockMovementDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.StockMovement;
import com.afriklonnya.sfe.dev.backend.services.v1.StockMovementV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.StockMovementSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/stock-movements")
@RequiredArgsConstructor
@Tag(name = "Stock Movements", description = "API pour la gestion de l'historique des mouvements de stock")
public class StockMovementV1Controller {

    private final StockMovementV1Service stockMovementService;

    // ============ CREATE (Ajustement manuel) ============
    @PostMapping
    @Operation(summary = "Créer un mouvement de stock manuel (réapprovisionnement, sortie, ajustement)")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_CREATE')")
    public ResponseEntity<StockMovementResponseDTO> createStockMovement(@Valid @RequestBody StockMovementCreateDTO createDTO) {
        StockMovementResponseDTO response = stockMovementService.createStockMovement(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    // ============ READ (Paginé) ============
    @GetMapping
    @Operation(summary = "Lister tous les mouvements de stock (paginé, avec filtres)")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_VIEW')")
    public ResponseEntity<Page<StockMovementResponseDTO>> getAllStockMovements(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<StockMovement> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                StockMovementSpecification::build
        );
        Page<StockMovementResponseDTO> response = stockMovementService.getAllStockMovements(spec, pageable);
        return ResponseEntity.ok(response);
    }

    // ============ READ (ById) ============
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un mouvement de stock par ID")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_VIEW')")
    public ResponseEntity<StockMovementResponseDTO> getStockMovementById(@PathVariable UUID id) {
        StockMovementResponseDTO response = stockMovementService.getStockMovementById(id);
        return ResponseEntity.ok(response);
    }

    // ============ UPDATE ============
    @PutMapping
    @Operation(summary = "Mettre à jour un mouvement de stock (uniquement la note ou le statut)")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_UPDATE')")
    public ResponseEntity<StockMovementResponseDTO> updateStockMovement(@Valid @RequestBody StockMovementUpdateDTO updateDTO) {
        StockMovementResponseDTO response = stockMovementService.updateStockMovement(updateDTO);
        return ResponseEntity.ok(response);
    }

    // ============ DELETE (One) ============
    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un mouvement de stock (soft delete)")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_DELETE')")
    public ResponseEntity<Void> deleteStockMovement(@PathVariable UUID id) {
        stockMovementService.deleteStockMovement(id);
        return ResponseEntity.noContent().build();
    }

    // ============ DELETE (Bulk) ============
    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs mouvements de stock en masse")
    @PreAuthorize("hasAuthority('SFE_STOCK_MOVEMENT_BULK_DELETE')")
    public ResponseEntity<Void> deleteStockMovementsInBulk(@RequestBody List<UUID> ids) {
        stockMovementService.deleteStockMovementsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
