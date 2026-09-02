package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.taxgroup.TaxGroupUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.TaxGroup;
import com.afriklonnya.sfe.dev.backend.services.v1.TaxGroupV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.TaxGroupSpecification;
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
@RequestMapping("/v1/tax-groups")
@RequiredArgsConstructor
@Tag(name = "Tax Groups", description = "API pour la gestion des groupes de TVA")
public class TaxGroupV1Controller {

    private final TaxGroupV1Service taxGroupService;

    @PostMapping
    @Operation(summary = "Créer un groupe de TVA")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_CREATE')")
    public ResponseEntity<TaxGroupResponseDTO> createTaxGroup(@Valid @RequestBody TaxGroupCreateDTO createDTO) {
        TaxGroupResponseDTO response = taxGroupService.createTaxGroup(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les groupes de TVA (paginé)")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_VIEW')")
    public ResponseEntity<Page<TaxGroupResponseDTO>> getAllTaxGroups(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<TaxGroup> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                TaxGroupSpecification::build
        );
        Page<TaxGroupResponseDTO> response = taxGroupService.getAllTaxGroups(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un groupe de TVA par ID")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_VIEW')")
    public ResponseEntity<TaxGroupResponseDTO> getTaxGroupById(@PathVariable UUID id) {
        TaxGroupResponseDTO response = taxGroupService.getTaxGroupById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un groupe de TVA")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_UPDATE')")
    public ResponseEntity<TaxGroupResponseDTO> updateTaxGroup(@Valid @RequestBody TaxGroupUpdateDTO updateDTO) {
        TaxGroupResponseDTO response = taxGroupService.updateTaxGroup(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un groupe de TVA par ID")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_DELETE')")
    public ResponseEntity<Void> deleteTaxGroup(@PathVariable UUID id) {
        taxGroupService.deleteTaxGroup(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs groupes de TVA par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_TAXGROUP_BULK_DELETE')")
    public ResponseEntity<Void> deleteTaxGroupsInBulk(@RequestBody List<UUID> ids) {
        taxGroupService.deleteTaxGroupsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
