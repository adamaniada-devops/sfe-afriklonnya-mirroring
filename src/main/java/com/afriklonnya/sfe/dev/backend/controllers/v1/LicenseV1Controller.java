package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.LicenseDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import com.afriklonnya.sfe.dev.backend.services.v1.LicenseV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.LicenseSpecification;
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
@RequestMapping("/v1/licenses")
@RequiredArgsConstructor
@Tag(name = "Licences", description = "API de gestion des licences (admin uniquement)")
public class LicenseV1Controller {

    private final LicenseV1Service licenseService;

    @PostMapping
    @Operation(summary = "Créer une licence signée")
    @PreAuthorize("hasAuthority('SFE_LICENSE_CREATE')")
    public ResponseEntity<LicenseResponseDTO> createLicense(@Valid @RequestBody LicenseCreateDTO createDTO) {
        try {
            LicenseResponseDTO response = licenseService.createLicense(createDTO);
            return new ResponseEntity<>(response, HttpStatus.CREATED);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(null);
        }
    }

    @GetMapping
    @Operation(summary = "Lister les licences (paginé)")
    @PreAuthorize("hasAuthority('SFE_LICENSE_VIEW')")
    public ResponseEntity<Page<LicenseResponseDTO>> getAllLicenses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<LicenseEntity> spec = CustomPageableUtils.buildSpecification(search, filters, LicenseSpecification::build);
        Page<LicenseResponseDTO> response = licenseService.getAllLicenses(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une licence par ID")
    @PreAuthorize("hasAuthority('SFE_LICENSE_VIEW')")
    public ResponseEntity<LicenseResponseDTO> getLicenseById(@PathVariable UUID id) {
        LicenseResponseDTO response = licenseService.getLicenseById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/revoke")
    @Operation(summary = "Révoquer une licence")
    @PreAuthorize("hasAuthority('SFE_LICENSE_REVOKE')")
    public ResponseEntity<LicenseResponseDTO> revokeLicense(@PathVariable UUID id) {
        licenseService.revokeLicense(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping
    @Operation(summary = "Mettre à jour le statut de révocation")
    @PreAuthorize("hasAuthority('SFE_LICENSE_UPDATE')")
    public ResponseEntity<LicenseResponseDTO> updateLicense(@Valid @RequestBody LicenseUpdateDTO updateDTO) {
        LicenseResponseDTO response = licenseService.updateLicense(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une licence (soft delete)")
    @PreAuthorize("hasAuthority('SFE_LICENSE_DELETE')")
    public ResponseEntity<Void> deleteLicense(@PathVariable UUID id) {
        licenseService.deleteLicense(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs licences (soft delete)")
    @PreAuthorize("hasAuthority('SFE_LICENSE_BULK_DELETE')")
    public ResponseEntity<Void> deleteLicensesInBulk(@RequestBody List<UUID> ids) {
        licenseService.deleteLicensesInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
