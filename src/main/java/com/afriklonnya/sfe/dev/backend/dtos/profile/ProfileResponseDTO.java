package com.afriklonnya.sfe.dev.backend.dtos.profile;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProfileResponseDTO extends AbstractAuditingDTO {

    private String name;
    private String description;
    private UUID taxpayerId;            // ID du contribuable associé
    private Set<UUID> permissionIds;    // Liste des IDs des permissions associées

    // Hérite de AbstractAuditingDTO : id, version, createdBy, createdAt, updatedBy, updatedAt, active
}
