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

import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.mcfconfig.McfConfigUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.McfConfig;
import com.afriklonnya.sfe.dev.backend.services.v1.McfConfigV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.McfConfigSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/mcf-configs")
@RequiredArgsConstructor
@Tag(name = "MCF Configurations", description = "API pour la gestion des configurations MCF")
public class McfConfigV1Controller {

    private final McfConfigV1Service mcfConfigService;

    // ---------------------------------------------------------------------
    // CREATE (admin / classique)
    // ---------------------------------------------------------------------

    @PostMapping
    @Operation(summary = "Créer une configuration MCF")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_CREATE')")
    public ResponseEntity<McfConfigResponseDTO> createConfig(@Valid @RequestBody McfConfigCreateDTO createDTO) {
        McfConfigResponseDTO response = mcfConfigService.createConfig(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    // ---------------------------------------------------------------------
    // CREATE OR UPDATE par taxpayer de l'utilisateur connecté (upsert)
    // ---------------------------------------------------------------------

    @PostMapping("/me")
    @Operation(summary = "Créer ou mettre à jour la configuration MCF du taxpayer de l'utilisateur connecté")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_CREATE') or hasAuthority('SFE_MCF_CONFIG_UPDATE')")
    public ResponseEntity<McfConfigResponseDTO> createOrUpdateCurrentUserConfig(
            @Valid @RequestBody McfConfigCreateDTO dto) {
        McfConfigResponseDTO response = mcfConfigService.createOrUpdateCurrentUserConfig(dto);
        return ResponseEntity.ok(response);
    }

    // ---------------------------------------------------------------------
    // READ
    // ---------------------------------------------------------------------

    @GetMapping
    @Operation(summary = "Lister toutes les configurations MCF (paginé)")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_VIEW')")
    public ResponseEntity<Page<McfConfigResponseDTO>> getAllConfigs(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<McfConfig> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                McfConfigSpecification::build
        );
        Page<McfConfigResponseDTO> response = mcfConfigService.getAllConfigs(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me-or-first")
    @Operation(summary = "Récupère la config MCF de l'utilisateur connecté, ou la première config disponible")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_VIEW')")
    public ResponseEntity<McfConfigResponseDTO> getCurrentUserConfigOrFirstLine() {
        McfConfigResponseDTO response = mcfConfigService.getCurrentUserConfigOrFirstLine();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Récupère la configuration MCF du taxpayer de l'utilisateur connecté")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_VIEW')")
    public ResponseEntity<McfConfigResponseDTO> getCurrentUserConfig() {
        McfConfigResponseDTO response = mcfConfigService.getCurrentUserConfig();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une configuration MCF par ID")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_VIEW')")
    public ResponseEntity<McfConfigResponseDTO> getConfigById(@PathVariable UUID id) {
        McfConfigResponseDTO response = mcfConfigService.getConfigById(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/by-taxpayer/{taxpayerId}")
    @Operation(summary = "Récupérer la configuration MCF d'un contribuable")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_VIEW')")
    public ResponseEntity<McfConfigResponseDTO> getConfigByTaxpayerId(@PathVariable UUID taxpayerId) {
        McfConfigResponseDTO response = mcfConfigService.getConfigByTaxpayerId(taxpayerId);
        return ResponseEntity.ok(response);
    }

    // ---------------------------------------------------------------------
    // UPDATE (par ID + optimistic lock)
    // ---------------------------------------------------------------------

    @PutMapping
    @Operation(summary = "Mettre à jour une configuration MCF")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_UPDATE')")
    public ResponseEntity<McfConfigResponseDTO> updateConfig(@Valid @RequestBody McfConfigUpdateDTO updateDTO) {
        McfConfigResponseDTO response = mcfConfigService.updateConfig(updateDTO);
        return ResponseEntity.ok(response);
    }

    // ---------------------------------------------------------------------
    // DELETE
    // ---------------------------------------------------------------------

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une configuration MCF par ID")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_DELETE')")
    public ResponseEntity<Void> deleteConfig(@PathVariable UUID id) {
        mcfConfigService.deleteConfig(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs configurations MCF par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_MCF_CONFIG_BULK_DELETE')")
    public ResponseEntity<Void> deleteConfigsInBulk(@RequestBody List<UUID> ids) {
        mcfConfigService.deleteConfigsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
