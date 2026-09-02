package com.afriklonnya.sfe.dev.backend.dtos.mcfconfig;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class McfConfigUpdateDTO {

    @NotNull(message = "L'ID de la configuration est requis")
    private UUID id;

    @NotNull(message = "La version est requise pour la mise à jour")
    private Integer version;

    @Size(min = 1, max = 10, message = "Le mode doit être 'serial' ou 'network'")
    private String mode;

    @Size(max = 255, message = "Le nom du port série ne peut pas dépasser 255 caractères")
    private String serialPortName;

    @Min(value = 1, message = "Le débit série doit être au moins 1")
    @Max(value = 921600, message = "Le débit série ne peut pas dépasser 921600")
    private Integer serialBaudRate;

    @Min(value = 5, message = "Le nombre de bits de données série doit être entre 5 et 8")
    @Max(value = 8, message = "Le nombre de bits de données série doit être entre 5 et 8")
    private Integer serialDataBits;

    @Min(value = 1, message = "Le nombre de bits de stop série doit être 1 ou 2")
    @Max(value = 2, message = "Le nombre de bits de stop série doit être 1 ou 2")
    private Integer serialStopBits;

    @Size(max = 10, message = "La parité série ne peut pas dépasser 10 caractères")
    private String serialParity;

    @Size(max = 255, message = "L'hôte réseau ne peut pas dépasser 255 caractères")
    private String networkHost;

    @Min(value = 1, message = "Le port réseau doit être entre 1 et 65535")
    @Max(value = 65535, message = "Le port réseau doit être entre 1 et 65535")
    private Integer networkPort;

    @Min(value = 100, message = "Le timeout réseau doit être au moins 100 ms")
    @Max(value = 30000, message = "Le timeout réseau ne peut pas dépasser 30000 ms")
    private Integer networkTimeoutMs;

    private Boolean active;
}
