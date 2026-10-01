package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import jakarta.validation.constraints.*;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class CustomerDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CustomerCreateDTO {   // ✅ static ajouté

        @NotNull(message = "Le type de client est obligatoire")
        private CustomerType customerType;

        @Size(max = 50, message = "L'IFU ne peut pas dépasser 50 caractères")
        private String ifu;

        @Size(max = 50, message = "Le RCCM ne peut pas dépasser 50 caractères")
        private String rccm;

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 150, message = "Le nom ne peut pas dépasser 150 caractères")
        private String name;

        @Size(max = 150, message = "La raison sociale ne peut pas dépasser 150 caractères")
        private String companyName;

        @Size(max = 1000, message = "L'adresse ne peut pas dépasser 1000 caractères")
        private String address;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        private Boolean active = true;

        // Validation conditionnelle : si IFU obligatoire, il doit être fourni
        public boolean isIfuValid() {
            if (customerType != null && customerType.isIfuRequired()) {
                return ifu != null && !ifu.isBlank();
            }
            return true;
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CustomerResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private UUID taxpayerId;
        private CustomerType customerType;
        private String ifu;
        private String rccm;
        private String name;
        private String companyName;
        private String address;
        private String phone;
        private String email;

        // Hérite de AbstractAuditingDTO : id, version, createdBy, createdAt, updatedBy, updatedAt, active
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CustomerUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        private UUID taxpayerId;

        private CustomerType customerType;

        @Size(max = 50, message = "L'IFU ne peut pas dépasser 50 caractères")
        private String ifu;

        @Size(max = 50, message = "Le RCCM ne peut pas dépasser 50 caractères")
        private String rccm;

        @Size(max = 150, message = "Le nom ne peut pas dépasser 150 caractères")
        private String name;

        @Size(max = 150, message = "La raison sociale ne peut pas dépasser 150 caractères")
        private String companyName;

        @Size(max = 1000, message = "L'adresse ne peut pas dépasser 1000 caractères")
        private String address;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        private Boolean active;
    }
}
