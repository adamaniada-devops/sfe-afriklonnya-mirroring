package com.afriklonnya.sfe.dev.backend.dtos.bankaccount;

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
public class BankAccountUpdateDTO {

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
