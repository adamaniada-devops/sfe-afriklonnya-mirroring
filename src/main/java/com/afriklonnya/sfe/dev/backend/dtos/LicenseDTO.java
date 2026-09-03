package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class LicenseDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LicenseCreateDTO {
        @NotBlank(message = "L'IFU du contribuable est obligatoire")
        private String taxpayerIfu;

        @NotNull
        @FutureOrPresent
        private LocalDate expiryDate;

        @Positive
        private int maxUsers;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LicenseResponseDTO extends AbstractAuditingDTO {
        private String licenseKey;
        private String taxpayerIfu;
        private String taxpayerName;
        private LocalDate expiryDate;
        private int maxUsers;
        private boolean revoked;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LicenseUpdateDTO {
        @NotNull
        private UUID id;
        @NotNull
        private Integer version;
        @NotNull
        private Boolean revoked;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LicenseActivationDTO {
        @NotBlank(message = "La clé de licence est obligatoire")
        private String licenseKey;
    }
}
