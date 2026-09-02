package com.afriklonnya.sfe.dev.backend.dtos.withholdingtaxgroup;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WithholdingTaxGroupUpdateDTO {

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
