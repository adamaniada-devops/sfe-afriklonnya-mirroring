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

import com.afriklonnya.sfe.dev.backend.dtos.AuthDTO.UserInfoResponse;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.services.v1.AuthV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.UserV1Service;
import com.afriklonnya.sfe.dev.backend.specifications.UserSpecification;
import com.afriklonnya.sfe.dev.backend.utils.CustomPageableUtils;
import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "API pour la gestion des utilisateurs")
public class UserV1Controller {

    private final UserV1Service userService;
    private final AuthV1Service authService;

    @PostMapping
    @Operation(summary = "Créer un utilisateur")
    @PreAuthorize("hasAuthority('SFE_USER_CREATE')")
    public ResponseEntity<UserResponseDTO> createUser(@Valid @RequestBody UserCreateDTO createDTO) {
        UserResponseDTO response = userService.createUser(createDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Lister tous les utilisateurs (paginé)")
    @PreAuthorize("hasAuthority('SFE_USER_VIEW')")
    public ResponseEntity<Page<UserResponseDTO>> getAllUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String[] filter,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String[] sort
    ) {
        Pageable pageable = CustomPageableUtils.buildPageable(page, size, sort);
        Map<String, Object> filters = CustomPageableUtils.parseFilters(filter);
        Specification<User> spec = CustomPageableUtils.buildSpecification(
                search,
                filters,
                UserSpecification::build
        );
        Page<UserResponseDTO> response = userService.getAllUsers(spec, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un utilisateur par ID")
    @PreAuthorize("hasAuthority('SFE_USER_VIEW')")
    public ResponseEntity<UserResponseDTO> getUserById(@PathVariable UUID id) {
        UserResponseDTO response = userService.getUserById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Mettre à jour un utilisateur")
    @PreAuthorize("hasAuthority('SFE_USER_UPDATE')")
    public ResponseEntity<UserResponseDTO> updateUser(@Valid @RequestBody UserUpdateDTO updateDTO) {
        UserResponseDTO response = userService.updateUser(updateDTO);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un utilisateur par ID")
    @PreAuthorize("hasAuthority('SFE_USER_DELETE')")
    public ResponseEntity<Void> deleteUser(@PathVariable UUID id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bulk")
    @Operation(summary = "Supprimer plusieurs utilisateurs par ID (en masse)")
    @PreAuthorize("hasAuthority('SFE_USER_BULK_DELETE')")
    public ResponseEntity<Void> deleteUsersInBulk(@RequestBody List<UUID> ids) {
        userService.deleteUsersInBulk(ids);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "Informations de l'utilisateur courant")
    public ResponseEntity<UserInfoResponse> getCurrentUser(@AuthenticationPrincipal UserPrincipal principal) {
        UUID userId = principal.getId();
        UserInfoResponse response = authService.getCurrentUser(userId);
        return ResponseEntity.ok(response);
    }
}
