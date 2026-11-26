package com.afriklonnya.sfe.dev.backend.controllers.v1;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.afriklonnya.sfe.dev.backend.dtos.TaxpayerDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.services.v1.TaxpayerV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.TaxpayerLogoService;
import com.afriklonnya.sfe.dev.backend.specifications.TaxpayerSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/taxpayers")
@RequiredArgsConstructor
@Tag(name = "Taxpayers", description = "API pour la gestion des contribuables")
public class TaxpayerV1Controller {

    private final TaxpayerV1Service taxpayerService;
    private final TaxpayerLogoService taxpayerLogoService;
    private final UserUtils userUtils;

    @PostMapping
    @Operation(summary = "Créer un contribuable")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_CREATE')")
    public ResponseEntity<TaxpayerResponseDTO> createTaxpayer(@Valid @RequestBody TaxpayerCreateDTO createDTO) {
        TaxpayerResponseDTO response = taxpayerService.createTaxpayer(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les contribuables (paginé)")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_VIEW')")
    public ResponseEntity<Page<TaxpayerResponseDTO>> getAllTaxpayers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Taxpayer> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                TaxpayerSpecification::build
        );
        Page<TaxpayerResponseDTO> response = taxpayerService.getAllTaxpayers(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Contribuable rattaché à l'utilisateur connecté")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<TaxpayerResponseDTO> getCurrentTaxpayer() {
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté.");
        }
        return ResponseEntity.ok(taxpayerService.getTaxpayerById(taxpayerId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un contribuable par ID")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_VIEW')")
    public ResponseEntity<TaxpayerResponseDTO> getTaxpayerById(@PathVariable UUID id) {
        TaxpayerResponseDTO response = taxpayerService.getTaxpayerById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un contribuable")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_UPDATE')")
    public ResponseEntity<TaxpayerResponseDTO> updateTaxpayer(@Valid @RequestBody TaxpayerUpdateDTO updateDTO) {
        TaxpayerResponseDTO response = taxpayerService.updateTaxpayer(updateDTO);
        return ResponseEntity.ok(response);
    }

    @PutMapping(value = "/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Téléverser le logo PNG/JPEG d'un contribuable")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_UPDATE')")
    public ResponseEntity<Void> uploadTaxpayerLogo(@PathVariable UUID id, @RequestPart("file") MultipartFile file)
            throws java.io.IOException {
        taxpayerLogoService.upload(id, file);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/{id}/logo", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "Récupérer le logo d'un contribuable")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_VIEW')")
    public ResponseEntity<byte[]> getTaxpayerLogo(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(taxpayerLogoService.getImage(id));
    }

    @DeleteMapping("/{id}/logo")
    @Operation(summary = "Supprimer le logo d'un contribuable")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_UPDATE')")
    public ResponseEntity<Void> deleteTaxpayerLogo(@PathVariable UUID id) {
        taxpayerLogoService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un contribuable par ID")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_DELETE')")
    public ResponseEntity<Void> deleteTaxpayer(@PathVariable UUID id) {
        taxpayerService.deleteTaxpayer(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs contribuables par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_TAXPAYER_BULK_DELETE')")
    public ResponseEntity<Void> deleteTaxpayersInBulk(@RequestBody List<UUID> ids) {
        taxpayerService.deleteTaxpayersInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
