package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class PermissionDTO {

    /**
     * DTO pour la création d'une permission.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionCreateDTO {

        @NotBlank(message = "Le nom de la permission est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active = true;
    }

    /**
     * DTO de réponse pour une permission.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionResponseDTO extends AbstractAuditingDTO {

        private String name;
        private String description;
    }

    /**
     * DTO pour la mise à jour d'une permission.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionUpdateDTO {

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active;
    }
}
