package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.afriklonnya.sfe.dev.backend.dtos.bankaccount.BankAccountCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.bankaccount.BankAccountResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.bankaccount.BankAccountUpdateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.profile.ProfileCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserCreateDTO;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class TaxpayerDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxpayerCreateDTO {

        @NotBlank(message = "Le nom commercial est obligatoire")
        @Size(max = 150, message = "Le nom commercial ne peut pas dépasser 150 caractères")
        private String tradeName;

        @NotBlank(message = "L'IFU est obligatoire")
        @Size(max = 50, message = "L'IFU ne peut pas dépasser 50 caractères")
        private String ifu;

        @Size(max = 50, message = "Le RCCM ne peut pas dépasser 50 caractères")
        private String rccm;

        @Size(max = 1000, message = "L'adresse ne peut pas dépasser 1000 caractères")
        private String address;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        @Size(max = 150, message = "Le service des impôts ne peut pas dépasser 150 caractères")
        private String taxOffice;

        @Size(max = 100, message = "Le régime d'imposition ne peut pas dépasser 100 caractères")
        private String taxRegime;

        @Size(max = 500, message = "L'URL du logo ne peut pas dépasser 500 caractères")
        private String logoUrl;

        private Boolean active = true;

        private List<BankAccountCreateDTO> bankAccounts = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxpayerResponseDTO extends AbstractAuditingDTO {

        private String tradeName;
        private String ifu;
        private String rccm;
        private String address;
        private String phone;
        private String email;
        private String taxOffice;
        private String taxRegime;
        private String logoUrl;

        // Comptes bancaires
        private List<BankAccountResponseDTO> bankAccounts = new ArrayList<>();

        // Ajout des clés de licence
        private List<String> licenseKeys = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxpayerUpdateDTO {

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 150, message = "Le nom commercial ne peut pas dépasser 150 caractères")
        private String tradeName;

        @Size(max = 50, message = "L'IFU ne peut pas dépasser 50 caractères")
        private String ifu;

        @Size(max = 50, message = "Le RCCM ne peut pas dépasser 50 caractères")
        private String rccm;

        @Size(max = 1000, message = "L'adresse ne peut pas dépasser 1000 caractères")
        private String address;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        @Email(message = "L'email doit être valide")
        @Size(max = 100, message = "L'email ne peut pas dépasser 100 caractères")
        private String email;

        @Size(max = 150, message = "Le service des impôts ne peut pas dépasser 150 caractères")
        private String taxOffice;

        @Size(max = 100, message = "Le régime d'imposition ne peut pas dépasser 100 caractères")
        private String taxRegime;

        @Size(max = 500, message = "L'URL du logo ne peut pas dépasser 500 caractères")
        private String logoUrl;

        private Boolean active;

        private List<BankAccountUpdateDTO> bankAccounts = new ArrayList<>();
    }
}
