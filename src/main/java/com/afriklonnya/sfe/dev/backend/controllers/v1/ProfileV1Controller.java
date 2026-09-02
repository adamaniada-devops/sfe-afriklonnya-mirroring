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

import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.services.v1.ProfileV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.ProfileSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/profiles")
@RequiredArgsConstructor
@Tag(name = "Profiles", description = "API pour la gestion des profils")
public class ProfileV1Controller {

    private final ProfileV1Service profileService;

    @PostMapping
    @Operation(summary = "Créer un profil")
    @PreAuthorize("hasAuthority('SFE_PROFILE_CREATE')")
    public ResponseEntity<ProfileResponseDTO> createProfile(@Valid @RequestBody ProfileCreateDTO createDTO) {
        ProfileResponseDTO response = profileService.createProfile(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les profils (paginé)")
    @PreAuthorize("hasAuthority('SFE_PROFILE_VIEW')")
    public ResponseEntity<Page<ProfileResponseDTO>> getAllProfiles(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<Profile> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                ProfileSpecification::build
        );
        Page<ProfileResponseDTO> response = profileService.getAllProfiles(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un profil par ID")
    @PreAuthorize("hasAuthority('SFE_PROFILE_VIEW')")
    public ResponseEntity<ProfileResponseDTO> getProfileById(@PathVariable UUID id) {
        ProfileResponseDTO response = profileService.getProfileById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un profil")
    @PreAuthorize("hasAuthority('SFE_PROFILE_UPDATE')")
    public ResponseEntity<ProfileResponseDTO> updateProfile(@Valid @RequestBody ProfileUpdateDTO updateDTO) {
        ProfileResponseDTO response = profileService.updateProfile(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un profil par ID")
    @PreAuthorize("hasAuthority('SFE_PROFILE_DELETE')")
    public ResponseEntity<Void> deleteProfile(@PathVariable UUID id) {
        profileService.deleteProfile(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs profils par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_PROFILE_BULK_DELETE')")
    public ResponseEntity<Void> deleteProfilesInBulk(@RequestBody List<UUID> ids) {
        profileService.deleteProfilesInBulk(ids);
        return ResponseEntity.noContent().build();
    }
}
