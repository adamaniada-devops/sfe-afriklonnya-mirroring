package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class ProfileDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Le nom du profil est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Set<UUID> permissionIds;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String name;
        private String description;
        private UUID taxpayerId;            // ID du contribuable associé
        private Set<UUID> permissionIds;    // Liste des IDs des permissions associées

        // Hérite de AbstractAuditingDTO : id, version, createdBy, createdAt, updatedBy, updatedAt, active
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private UUID taxpayerId;

        private Set<UUID> permissionIds;  // Remplace l'ensemble des permissions

        private Boolean active;
    }
}
