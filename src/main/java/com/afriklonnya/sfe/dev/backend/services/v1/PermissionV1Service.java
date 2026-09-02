package com.afriklonnya.sfe.dev.backend.services.v1;

import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.afriklonnya.sfe.dev.backend.dtos.PermissionDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.repositories.PermissionRepository;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PermissionV1Service {

    private static final String PERMISSION_NOT_FOUND_MESSAGE = "Permission not found with id: ";

    private final PermissionRepository permissionRepository;
    private final ModelMapper modelMapper;

    @Transactional
    public PermissionResponseDTO createPermission(PermissionCreateDTO createDTO) {
        Permission permission = Objects.requireNonNull(
            modelMapper.map(createDTO, Permission.class),
            "Failed to map PermissionCreateDTO to Permission entity"
        );
        permission = permissionRepository.save(permission);
        return modelMapper.map(permission, PermissionResponseDTO.class);
    }

    @Transactional(readOnly = true)
    public Page<PermissionResponseDTO> getAllPermissions(Specification<Permission> spec, Pageable pageable) {
        Specification<Permission> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return permissionRepository.findAll(nonNullSpec, nonNullPageable)
                .map(permission -> modelMapper.map(permission, PermissionResponseDTO.class));
    }

    @Transactional(readOnly = true)
    public PermissionResponseDTO getPermissionById(UUID id) {
        Permission permission = permissionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(PERMISSION_NOT_FOUND_MESSAGE + id));
        return modelMapper.map(permission, PermissionResponseDTO.class);
    }

    @Transactional
    public PermissionResponseDTO updatePermission(PermissionUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "PermissionUpdateDTO cannot be null");
        UUID permissionId = Objects.requireNonNull(updateDTO.getId(), "Permission ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Permission existing = permissionRepository.findById(permissionId)
                .orElseThrow(() -> new EntityNotFoundException(PERMISSION_NOT_FOUND_MESSAGE + permissionId));

        Integer currentVersion = existing.getVersion();
        if (!currentVersion.equals(version)) {
            throw new OptimisticLockingFailureException(
                "Permission with id " + permissionId + " has been modified by another transaction. " +
                "Current version: " + currentVersion + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        if (updateDTO.getName() != null) {
            existing.setName(updateDTO.getName());
            hasChanges = true;
        }
        if (updateDTO.getDescription() != null) {
            existing.setDescription(updateDTO.getDescription());
            hasChanges = true;
        }
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            existing.sanitizeInput();
            existing = permissionRepository.save(existing);
        }

        return Objects.requireNonNull(
            modelMapper.map(existing, PermissionResponseDTO.class),
            "Mapping of Permission to PermissionResponseDTO returned null"
        );
    }

    @Transactional
    public void deletePermission(UUID id) {
        Permission permission = permissionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(PERMISSION_NOT_FOUND_MESSAGE + id));
        permission.setDeleted(true);
        permissionRepository.save(permission);
    }

    @Transactional
    public void deletePermissionsInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            permissionRepository.softDeleteAllById(ids);
        }
    }
}
