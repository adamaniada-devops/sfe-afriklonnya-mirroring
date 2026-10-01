package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.*;
import lombok.*;

import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class PointOfSaleDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PointOfSaleCreateDTO {   // ✅ static ajouté

        @Size(max = 50, message = "Le code PDV ne peut pas dépasser 50 caractères")
        private String posCode; // optionnel : généré depuis `name` si absent

        @NotBlank(message = "Le nom du point de vente est obligatoire")
        @Size(max = 150, message = "Le nom ne peut pas dépasser 150 caractères")
        private String name;

        @Size(max = 1000, message = "L'adresse physique ne peut pas dépasser 1000 caractères")
        private String physicalAddress;

        @Pattern(regexp = "^\\d{4}$", message = "La section doit contenir exactement 4 chiffres")
        private String section;

        @Pattern(regexp = "^\\d{3}$", message = "L'îlot doit contenir exactement 3 chiffres")
        private String blockNumber;

        @Pattern(regexp = "^\\d{4}$", message = "La parcelle doit contenir exactement 4 chiffres")
        private String plotNumber;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PointOfSaleResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private UUID taxpayerId;
        private String posCode;
        private String name;
        private String physicalAddress;
        private String section;
        private String blockNumber;
        private String plotNumber;
        private String phone;
        private String formattedCadastralAddress;
        private Boolean hasCompleteCadastralAddress; // utile pour le front
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PointOfSaleUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        private UUID taxpayerId;

        @Size(max = 50, message = "Le code PDV ne peut pas dépasser 50 caractères")
        private String posCode;

        @Size(max = 150, message = "Le nom ne peut pas dépasser 150 caractères")
        private String name;

        @Size(max = 1000, message = "L'adresse physique ne peut pas dépasser 1000 caractères")
        private String physicalAddress;

        @Pattern(regexp = "^\\d{4}$", message = "La section doit contenir exactement 4 chiffres")
        private String section;

        @Pattern(regexp = "^\\d{3}$", message = "L'îlot doit contenir exactement 3 chiffres")
        private String blockNumber;

        @Pattern(regexp = "^\\d{4}$", message = "La parcelle doit contenir exactement 4 chiffres")
        private String plotNumber;

        @Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
        private String phone;

        private Boolean active;
    }
}
