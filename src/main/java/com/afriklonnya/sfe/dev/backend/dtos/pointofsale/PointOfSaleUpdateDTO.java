package com.afriklonnya.sfe.dev.backend.dtos.pointofsale;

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
public class PointOfSaleUpdateDTO {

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
