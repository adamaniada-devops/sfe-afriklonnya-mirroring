package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class McfConfigDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class McfConfigCreateDTO {

        @NotNull(message = "Le mode est obligatoire (serial ou network)")
        @Pattern(regexp = "serial|network", message = "Le mode doit être 'serial' ou 'network'")
        private String mode;

        // Série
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

        // Réseau
        @Size(max = 255, message = "L'hôte réseau ne peut pas dépasser 255 caractères")
        private String networkHost;

        @Min(value = 1, message = "Le port réseau doit être entre 1 et 65535")
        @Max(value = 65535, message = "Le port réseau doit être entre 1 et 65535")
        private Integer networkPort;

        @Min(value = 100, message = "Le timeout réseau doit être au moins 100 ms")
        @Max(value = 30000, message = "Le timeout réseau ne peut pas dépasser 30000 ms")
        private Integer networkTimeoutMs;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder                                   // ← @Builder simple, pas @SuperBuilder
    @EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
    public static class McfConfigResponseDTO extends AbstractAuditingDTO {

        /**
         * Identifiant de la configuration. Utilisé pour la comparaison (equals/hashCode).
         *
         * NB : AbstractAuditingDTO déclare déjà un champ `id`. Ce champ le masque.
         * Si vous ne pouvez pas modifier le parent, conservez ce champ ici
         * (les getters/setters résoudront vers celui de la sous-classe).
         */
        @EqualsAndHashCode.Include
        private UUID id;

        private String mode;
        private String serialPortName;
        private Integer serialBaudRate;
        private Integer serialDataBits;
        private Integer serialStopBits;
        private String serialParity;
        private String networkHost;
        private Integer networkPort;
        private Integer networkTimeoutMs;
        private UUID taxpayerId;
        private String taxpayerName;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class McfConfigUpdateDTO {

        @NotNull(message = "L'ID de la configuration est requis")
        private UUID id;

        @NotNull(message = "La version est requise pour la mise à jour")
        private Integer version;

        @Pattern(regexp = "serial|network", message = "Le mode doit être 'serial' ou 'network'")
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
}
