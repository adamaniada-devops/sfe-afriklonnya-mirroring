package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup.WithholdingTaxGroupUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.WithholdingTaxGroup;
import com.afriklonnya.sfe.dev.backend.services.v1.WithholdingTaxGroupV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.WithholdingTaxGroupSpecification;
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
@RequestMapping("/v1/withholding-tax-groups")
@RequiredArgsConstructor
@Tag(name = "Withholding Tax Groups", description = "API pour la gestion des groupes de prélèvement à la source (PSVB)")
public class WithholdingTaxGroupV1Controller {

    private final WithholdingTaxGroupV1Service withholdingTaxGroupService;

    @PostMapping
    @Operation(summary = "Créer un groupe de prélèvement à la source")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_CREATE')")
    public ResponseEntity<WithholdingTaxGroupResponseDTO> createWithholdingTaxGroup(@Valid @RequestBody WithholdingTaxGroupCreateDTO createDTO) {
        WithholdingTaxGroupResponseDTO response = withholdingTaxGroupService.createWithholdingTaxGroup(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les groupes de prélèvement (paginé)")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_VIEW')")
    public ResponseEntity<Page<WithholdingTaxGroupResponseDTO>> getAllWithholdingTaxGroups(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort) {

        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<WithholdingTaxGroup> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                WithholdingTaxGroupSpecification::build
        );
        Page<WithholdingTaxGroupResponseDTO> response = withholdingTaxGroupService.getAllWithholdingTaxGroups(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un groupe de prélèvement par ID")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_VIEW')")
    public ResponseEntity<WithholdingTaxGroupResponseDTO> getWithholdingTaxGroupById(@PathVariable UUID id) {
        WithholdingTaxGroupResponseDTO response = withholdingTaxGroupService.getWithholdingTaxGroupById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un groupe de prélèvement")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_UPDATE')")
    public ResponseEntity<WithholdingTaxGroupResponseDTO> updateWithholdingTaxGroup(@Valid @RequestBody WithholdingTaxGroupUpdateDTO updateDTO) {
        WithholdingTaxGroupResponseDTO response = withholdingTaxGroupService.updateWithholdingTaxGroup(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un groupe de prélèvement par ID")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_DELETE')")
    public ResponseEntity<Void> deleteWithholdingTaxGroup(@PathVariable UUID id) {
        withholdingTaxGroupService.deleteWithholdingTaxGroup(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs groupes de prélèvement par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_WITHHOLDING_TAX_GROUP_BULK_DELETE')")
    public ResponseEntity<Void> deleteWithholdingTaxGroupsInBulk(@RequestBody List<UUID> ids) {
        withholdingTaxGroupService.deleteWithholdingTaxGroupsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
