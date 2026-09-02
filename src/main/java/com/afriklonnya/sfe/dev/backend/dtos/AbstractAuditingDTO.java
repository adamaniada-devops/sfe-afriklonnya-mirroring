package com.afriklonnya.sfe.dev.backend.dtos;

import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

// DTO de base pour les champs d'audit (réponse seulement)
@Getter
@Setter
public abstract class AbstractAuditingDTO {
    private UUID id;
    private Integer version;
    private String createdBy;
    private Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;
    private boolean active;
}
