package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.AuthDTO.*;
import com.afriklonnya.sfe.dev.backend.dtos.LicenseDTO.LicenseActivationDTO;
import com.afriklonnya.sfe.dev.backend.dtos.LicenseDTO.LicenseResponseDTO;
import com.afriklonnya.sfe.dev.backend.services.v1.AuthV1Service;
import com.afriklonnya.sfe.dev.backend.services.v1.LicenseV1Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "Endpoints d'authentification et gestion de compte")
public class AuthV1Controller {

    private final AuthV1Service authService;
    private final LicenseV1Service licenseV1Service;

    @PostMapping("/login")
    @Operation(summary = "Connexion utilisateur")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        log.debug("Tentative de login avec identifiant: {}", request.getIdentifier());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Déconnexion (révocation du token JWT)")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String authHeader) {
        authService.logout(authHeader);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rafraîchir le token JWT")
    public ResponseEntity<AuthResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/activate-license")
    @Operation(summary = "Activer une licence à partir de la clé seule")
    public ResponseEntity<LicenseResponseDTO> activateLicense(@Valid @RequestBody LicenseActivationDTO request) {
        LicenseResponseDTO response = licenseV1Service.activateLicense(request);
        return ResponseEntity.ok(response);
    }
}
