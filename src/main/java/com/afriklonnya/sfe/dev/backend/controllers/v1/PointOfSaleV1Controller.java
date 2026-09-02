package com.afriklonnya.sfe.dev.backend.controllers.v1;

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

import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pointofsale.PointOfSaleUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.PointOfSale;
import com.afriklonnya.sfe.dev.backend.services.v1.PointOfSaleV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.PointOfSaleSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/points-of-sale")
@RequiredArgsConstructor
@Tag(name = "Points of Sale", description = "API pour la gestion des points de vente (PDV)")
public class PointOfSaleV1Controller {

    private final PointOfSaleV1Service pointOfSaleService;

    @PostMapping
    @Operation(summary = "Créer un point de vente")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_CREATE')")
    public ResponseEntity<PointOfSaleResponseDTO> createPointOfSale(@Valid @RequestBody PointOfSaleCreateDTO createDTO) {
        PointOfSaleResponseDTO response = pointOfSaleService.createPointOfSale(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les points de vente (paginé)")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_VIEW')")
    public ResponseEntity<Page<PointOfSaleResponseDTO>> getAllPointsOfSale(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<PointOfSale> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                PointOfSaleSpecification::build
        );
        Page<PointOfSaleResponseDTO> response = pointOfSaleService.getAllPointsOfSale(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un point de vente par ID")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_VIEW')")
    public ResponseEntity<PointOfSaleResponseDTO> getPointOfSaleById(@PathVariable UUID id) {
        PointOfSaleResponseDTO response = pointOfSaleService.getPointOfSaleById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un point de vente")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_UPDATE')")
    public ResponseEntity<PointOfSaleResponseDTO> updatePointOfSale(@Valid @RequestBody PointOfSaleUpdateDTO updateDTO) {
        PointOfSaleResponseDTO response = pointOfSaleService.updatePointOfSale(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un point de vente par ID")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_DELETE')")
    public ResponseEntity<Void> deletePointOfSale(@PathVariable UUID id) {
        pointOfSaleService.deletePointOfSale(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs points de vente par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_POINTOFSALE_BULK_DELETE')")
    public ResponseEntity<Void> deletePointsOfSaleInBulk(@RequestBody List<UUID> ids) {
        pointOfSaleService.deletePointsOfSaleInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
