package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class TaxGroupDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxGroupCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @NotBlank(message = "Le label est obligatoire")
        @Size(max = 10, message = "Le label ne peut pas dépasser 10 caractères")
        private String label;

        @NotNull(message = "Le taux de TVA est obligatoire")
        @PositiveOrZero(message = "Le taux de TVA doit être positif ou zéro")
        private BigDecimal vatRate;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxGroupResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String name;
        private String label;
        private BigDecimal vatRate;
        private String description;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaxGroupUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 10, message = "Le label ne peut pas dépasser 10 caractères")
        private String label;

        @PositiveOrZero(message = "Le taux de TVA doit être positif ou zéro")
        private BigDecimal vatRate;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active;
    }
}
