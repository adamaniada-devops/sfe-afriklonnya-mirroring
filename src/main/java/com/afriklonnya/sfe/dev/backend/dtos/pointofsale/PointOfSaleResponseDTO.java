package com.afriklonnya.sfe.dev.backend.dtos.pointofsale;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PointOfSaleResponseDTO extends AbstractAuditingDTO {
    private UUID taxpayerId;
    private String posCode;
    private String name;
    private String physicalAddress;
    private String section;
    private String blockNumber;
    private String plotNumber;
    private String phone;
    // Optionnel : champ calculé pour l'affichage
    private String formattedCadastralAddress;

    // Hérite de AbstractAuditingDTO : id, version, createdBy, createdAt, updatedBy, updatedAt, active
}
