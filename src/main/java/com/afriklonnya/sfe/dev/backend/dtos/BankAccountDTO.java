package com.afriklonnya.sfe.dev.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class BankAccountDTO {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BankAccountCreateDTO {   // ✅ static ajouté

        @NotBlank(message = "Account number is required")
        @Size(max = 50, message = "Account number cannot exceed 50 characters")
        private String accountNumber;

        @Size(max = 100, message = "Bank name cannot exceed 100 characters")
        private String bankName;

        @Size(max = 10, message = "Currency code cannot exceed 10 characters")
        private String currency;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BankAccountResponseDTO extends AbstractAuditingDTO {   // ✅ static ajouté

        private String accountNumber;
        private String bankName;
        private String currency;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BankAccountUpdateDTO {

        @NotNull(message = "Account ID is required for update")
        private UUID id;

        @NotNull(message = "Version is required for update")
        private Integer version;

        @Size(max = 50, message = "Account number cannot exceed 50 characters")
        private String accountNumber;

        @Size(max = 100, message = "Bank name cannot exceed 100 characters")
        private String bankName;

        @Size(max = 10, message = "Currency code cannot exceed 10 characters")
        private String currency;
    }
}
