package com.afriklonnya.sfe.dev.backend.dtos.user;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateDTO {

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
