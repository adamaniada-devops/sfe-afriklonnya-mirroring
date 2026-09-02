package com.afriklonnya.sfe.dev.backend.dtos.profile;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProfileUpdateDTO {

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
