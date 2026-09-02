package com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WithholdingTaxGroupCreateDTO {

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
