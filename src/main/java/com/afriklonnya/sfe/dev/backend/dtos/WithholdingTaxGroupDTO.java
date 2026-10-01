/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 10:24:23
 * @LastEditTime: 2026-10-01 13:29:57
 * @LastEditors: NIADA Adama
 * @Description: 
 */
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
public class WithholdingTaxGroupDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WithholdingTaxGroupCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @NotBlank(message = "Le label est obligatoire")
        @Size(max = 10, message = "Le label ne peut pas dépasser 10 caractères")
        private String label;

        @NotNull(message = "Le taux de prélèvement est obligatoire")
        @PositiveOrZero(message = "Le taux de prélèvement doit être positif ou zéro")
        private BigDecimal taxRate;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active = true;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WithholdingTaxGroupResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String name;
        private String label;
        private BigDecimal taxRate;
        private String description;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WithholdingTaxGroupUpdateDTO {   // ✅ static ajouté

        @NotNull(message = "L'ID est requis pour la mise à jour")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        private String name;

        @Size(max = 10, message = "Le label ne peut pas dépasser 10 caractères")
        private String label;

        @PositiveOrZero(message = "Le taux de prélèvement doit être positif ou zéro")
        private BigDecimal taxRate;

        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        private String description;

        private Boolean active;
    }
}
