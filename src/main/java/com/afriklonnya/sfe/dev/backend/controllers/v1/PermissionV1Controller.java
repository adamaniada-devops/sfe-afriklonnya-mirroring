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

import com.afriklonnya.sfe.dev.backend.dtos.PermissionDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.services.v1.PermissionV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.PermissionSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/permissions")
@RequiredArgsConstructor
@Tag(name = "Permissions", description = "API pour la gestion des permissions")
public class PermissionV1Controller {

    private final PermissionV1Service permissionService;

    @PostMapping
    @Operation(summary = "Créer une permission")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_CREATE')")
    public ResponseEntity<PermissionResponseDTO> createPermission(@Valid @RequestBody PermissionCreateDTO permissionCreateDTO) {
        PermissionResponseDTO response = permissionService.createPermission(permissionCreateDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister toutes les permissions (paginé)")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_VIEW')")
    public ResponseEntity<Page<PermissionResponseDTO>> getAllPermissions(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Permission> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                PermissionSpecification::build
        );
        Page<PermissionResponseDTO> response = permissionService.getAllPermissions(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une permission par ID")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_VIEW')")
    public ResponseEntity<PermissionResponseDTO> getPermissionById(@PathVariable UUID id) {
        PermissionResponseDTO response = permissionService.getPermissionById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour une permission")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_UPDATE')")
    public ResponseEntity<PermissionResponseDTO> updatePermission(@Valid @RequestBody PermissionUpdateDTO permissionUpdateDTO) {
        PermissionResponseDTO response = permissionService.updatePermission(permissionUpdateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une permission par ID")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_DELETE')")
    public ResponseEntity<Void> deletePermission(@PathVariable UUID id) {
        permissionService.deletePermission(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs permissions par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_PERMISSION_BULK_DELETE')")
    public ResponseEntity<Void> deletePermissionsInBulk(@RequestBody List<UUID> ids) {
        permissionService.deletePermissionsInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
