package com.afriklonnya.sfe.dev.backend.services.v1;

import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Permission;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.PermissionRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;

import jakarta.persistence.EntityNotFoundException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfileV1Service {

    private static final String PROFILE_NOT_FOUND_MESSAGE = "Profile not found with id: ";
    private static final String TAXPAYER_NOT_FOUND_MESSAGE = "Taxpayer not found with id: ";
    private static final String PERMISSION_NOT_FOUND_MESSAGE = "Permission not found with id: ";

    private final ProfileRepository profileRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final PermissionRepository permissionRepository;
    private final ModelMapper modelMapper;
    private final UserUtils userUtils;

    @Transactional
    public ProfileResponseDTO createProfile(ProfileCreateDTO createDTO) {
        // 1. Récupérer l'ID du contribuable de l'utilisateur connecté
        UUID taxpayerId = userUtils.getCurrentUserTaxpayerId();
        if (taxpayerId == null) {
            throw new IllegalStateException("Aucun contribuable associé à l'utilisateur connecté");
        }

        // 2. Vérifier l'existence du contribuable
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_MESSAGE + taxpayerId));

        // 3. Vérifier l'unicité du nom pour ce contribuable
        if (profileRepository.existsByNameAndTaxpayerId(createDTO.getName(), taxpayerId)) {
            throw new IllegalArgumentException("A profile with name '" + createDTO.getName() +
                    "' already exists for your taxpayer");
        }

        // 4. Récupérer les permissions si fournies
        Set<Permission> permissions = new HashSet<>();
        if (createDTO.getPermissionIds() != null && !createDTO.getPermissionIds().isEmpty()) {
            permissions = createDTO.getPermissionIds().stream()
                    .map(permId -> permissionRepository.findById(permId)
                            .orElseThrow(() -> new EntityNotFoundException(PERMISSION_NOT_FOUND_MESSAGE + permId)))
                    .collect(Collectors.toSet());
        }

        // 5. Mapper et assembler l'entité
        Profile profile = modelMapper.map(createDTO, Profile.class);
        profile.setTaxpayer(taxpayer);
        profile.setPermissions(permissions);

        profile = profileRepository.save(profile);
        return mapToResponseDTO(profile);
    }

    @Transactional(readOnly = true)
    public Page<ProfileResponseDTO> getAllProfiles(Specification<Profile> spec, Pageable pageable) {
        Specification<Profile> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return profileRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public ProfileResponseDTO getProfileById(UUID id) {
        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(PROFILE_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(profile);
    }

    @Transactional
    public ProfileResponseDTO updateProfile(ProfileUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "ProfileUpdateDTO cannot be null");
        UUID profileId = Objects.requireNonNull(updateDTO.getId(), "Profile ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        Profile existing = profileRepository.findById(profileId)
                .orElseThrow(() -> new EntityNotFoundException(PROFILE_NOT_FOUND_MESSAGE + profileId));

        Integer currentVersion = existing.getVersion();
        if (!currentVersion.equals(version)) {
            throw new OptimisticLockingFailureException(
                "Profile with id " + profileId + " has been modified by another transaction. " +
                "Current version: " + currentVersion + ", sent version: " + version
            );
        }

        boolean hasChanges = false;

        // Mise à jour du nom
        if (updateDTO.getName() != null && !updateDTO.getName().equals(existing.getName())) {
            UUID effectiveTaxpayerId = existing.getTaxpayer().getId();
            if (profileRepository.existsByNameAndTaxpayerId(updateDTO.getName(), effectiveTaxpayerId)) {
                throw new IllegalArgumentException("A profile with name '" + updateDTO.getName() +
                        "' already exists for your taxpayer");
            }
            existing.setName(updateDTO.getName());
            hasChanges = true;
        }

        // Mise à jour de la description
        if (updateDTO.getDescription() != null) {
            existing.setDescription(updateDTO.getDescription());
            hasChanges = true;
        }

        // Mise à jour des permissions
        if (updateDTO.getPermissionIds() != null) {
            Set<Permission> newPermissions = updateDTO.getPermissionIds().stream()
                    .map(permId -> permissionRepository.findById(permId)
                            .orElseThrow(() -> new EntityNotFoundException(PERMISSION_NOT_FOUND_MESSAGE + permId)))
                    .collect(Collectors.toSet());
            existing.setPermissions(newPermissions);
            hasChanges = true;
        }

        // Mise à jour du statut actif
        if (updateDTO.getActive() != null) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            existing.sanitizeInput();
            existing = profileRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteProfile(UUID id) {
        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(PROFILE_NOT_FOUND_MESSAGE + id));
        profile.setDeleted(true);
        profileRepository.save(profile);
    }

    @Transactional
    public void deleteProfilesInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            profileRepository.softDeleteAllById(ids);
        }
    }

    // Méthode utilitaire de mapping
    private ProfileResponseDTO mapToResponseDTO(Profile profile) {
        ProfileResponseDTO dto = modelMapper.map(profile, ProfileResponseDTO.class);
        if (profile.getTaxpayer() != null) {
            dto.setTaxpayerId(profile.getTaxpayer().getId());
        }
        if (profile.getPermissions() != null && !profile.getPermissions().isEmpty()) {
            dto.setPermissionIds(profile.getPermissions().stream()
                    .map(Permission::getId)
                    .collect(Collectors.toSet()));
        } else {
            dto.setPermissionIds(Set.of());
        }
        return dto;
    }
}
