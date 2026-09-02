package com.afriklonnya.sfe.dev.backend.dtos.bankaccount;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BankAccountResponseDTO extends AbstractAuditingDTO {
    private String accountNumber;
    private String bankName;
    private String currency;
}
