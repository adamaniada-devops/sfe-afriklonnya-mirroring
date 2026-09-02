package com.afriklonnya.sfe.dev.backend.dtos.taxgroup;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TaxGroupResponseDTO extends AbstractAuditingDTO {

    private String name;
    private String label;
    private BigDecimal vatRate;
    private String description;
}
