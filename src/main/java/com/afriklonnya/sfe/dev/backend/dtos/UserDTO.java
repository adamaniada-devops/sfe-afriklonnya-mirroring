package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.*;

import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class UserDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
        private String firstName;

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String lastName;

        @Size(max = 50, message = "Le nom d'utilisateur ne peut pas dépasser 50 caractères")
        private String username;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        @Pattern(regexp = "^[0-9+\\s]+$", message = "Le téléphone ne doit contenir que des chiffres, espaces et le signe +")
        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 6, max = 255, message = "Le mot de passe doit avoir entre 6 et 255 caractères")
        private String password;

        private UUID profileId;

        private Boolean active = true;

        @AssertTrue(message = "Au moins un identifiant (username, email ou phone) doit être fourni")
        public boolean isAtLeastOneIdentifierPresent() {
            return (username != null && !username.isBlank()) ||
                (email != null && !email.isBlank()) ||
                (phone != null && !phone.isBlank());
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String firstName;
        private String lastName;
        private String username;
        private String email;
        private String phone;
        private UUID profileId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
        private String firstName;

        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String lastName;

        @Size(max = 50, message = "Le nom d'utilisateur ne peut pas dépasser 50 caractères")
        private String username;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        @Pattern(regexp = "^[0-9+\\s]+$", message = "Le téléphone ne doit contenir que des chiffres, espaces et le signe +")
        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @Size(min = 6, max = 255, message = "Le mot de passe doit avoir entre 6 et 255 caractères")
        private String password;

        private UUID profileId;

        private Boolean active;
    }
}
