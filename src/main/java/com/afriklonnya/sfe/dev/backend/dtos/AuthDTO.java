package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Set;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class AuthDTO {

    /**
     * DTO pour la réponse d'authentification.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuthResponse {
        private String token;
        private UUID userId;
        private String username;
        private String email;
        private String phone;
        private UUID profileId;
        private String profileName;
        private Set<String> permissions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginRequest {
        @NotBlank(message = "L'identifiant (username/email/phone) est obligatoire")
        private String identifier;

        @NotBlank(message = "Le mot de passe est obligatoire")
        private String password;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RefreshTokenRequest {
        @NotBlank(message = "Le refresh token est obligatoire")
        private String refreshToken;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisterRequest {
        @Size(max = 50, message = "Le username ne peut dépasser 50 caractères")
        private String username;

        @Size(max = 100, message = "L'email ne peut dépasser 100 caractères")
        private String email;

        @Size(max = 20, message = "Le téléphone ne peut dépasser 20 caractères")
        private String phone;

        @Size(min = 6, max = 255, message = "Le mot de passe doit contenir entre 6 et 255 caractères")
        private String password;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserInfoResponse {
        private UUID id;
        private String username;
        private String email;
        private String phone;
        private Boolean active;
        private String profileName;
        private Set<String> permissions;
    }

    /**
     * Réponse de l'endpoint /v1/auth/check.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuthCheckResponse {
        private boolean authenticated;
        private UUID userId;
        private String username;
        private String email;
        private String phone;
        private UUID profileId;
        private String profileName;
        private Set<String> permissions;
        private Long expiresIn;      // secondes restantes avant expiration du token
        private String reason;       // raison si authenticated = false
    }
}
