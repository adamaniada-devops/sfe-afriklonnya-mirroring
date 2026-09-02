package com.afriklonnya.sfe.dev.backend.dtos.auth;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {
    @Size(max = 50, message = "Le username ne peut dépasser 50 caractères")
    private String username;

    @Size(max = 100, message = "L'email ne peut dépasser 100 caractères")
    private String email;

    @Size(max = 20, message = "Le téléphone ne peut dépasser 20 caractères")
    private String phone;

    @Size(min = 6, max = 255, message = "Le mot de passe doit contenir entre 6 et 255 caractères")
    private String password;
}
