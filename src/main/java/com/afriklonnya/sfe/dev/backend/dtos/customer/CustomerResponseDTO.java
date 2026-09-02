package com.afriklonnya.sfe.dev.backend.dtos.customer;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import com.afriklonnya.sfe.dev.backend.enums.CustomerType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CustomerResponseDTO extends AbstractAuditingDTO {

    private UUID taxpayerId;
    private CustomerType customerType;
    private String ifu;
    private String rccm;
    private String name;
    private String companyName;
    private String address;
    private String phone;
    private String email;

    // Hérite de AbstractAuditingDTO : id, version, createdBy, createdAt, updatedBy, updatedAt, active
}
