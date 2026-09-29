package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDate;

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
    public static class LicenseResponseDTO {
        private String licenseKey;
        private String taxpayerIfu;
        private String taxpayerName;
        private LocalDate expiryDate;
        private int maxUsers;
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
