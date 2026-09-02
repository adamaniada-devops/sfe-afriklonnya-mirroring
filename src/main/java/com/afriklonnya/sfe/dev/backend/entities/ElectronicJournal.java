package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Journal électronique inaltérable (append-only).
 * Conforme aux spécifications SFE §2.23 et Arrêté N°2025-0047 Art.23.
 */
@Entity
@Table(name = "sfe_electronic_journal",
        indexes = {
            // === Index simples ===
            @Index(name = "idx_ej_event_timestamp", columnList = "event_timestamp"),
            @Index(name = "idx_ej_user_id", columnList = "user_id"),
            @Index(name = "idx_ej_event_type", columnList = "event_type"),
            @Index(name = "idx_ej_entity_type", columnList = "entity_type"),
            @Index(name = "idx_ej_invoice_number", columnList = "invoice_number"),
            @Index(name = "idx_ej_entity_id", columnList = "entity_id"),

            // === Index composites ===
            @Index(name = "idx_ej_user_date", columnList = "user_id, event_timestamp"),
            @Index(name = "idx_ej_event_date", columnList = "event_type, event_timestamp"),
            @Index(name = "idx_ej_entity_date", columnList = "entity_type, event_timestamp"),
            @Index(name = "idx_ej_invoice_date", columnList = "invoice_number, event_timestamp")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ElectronicJournal extends IdentifiableEntity {

    @CreationTimestamp
    @Column(name = "event_timestamp", nullable = false, updatable = false)
    private Instant eventTimestamp;

    @Column(name = "user_id", length = 50, nullable = false)
    private String userId;

    @Column(name = "event_type", length = 30, nullable = false)
    private String eventType;

    @Column(name = "entity_type", length = 50)
    private String entityType;

    @Column(name = "entity_id", columnDefinition = "UUID")
    private UUID entityId;

    @Column(name = "data_snapshot", columnDefinition = "TEXT", nullable = false)
    private String dataSnapshot;

    @Column(name = "invoice_number", length = 50)
    private String invoiceNumber;

    @Column(name = "security_hash", length = 256)
    private String securityHash;

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "additional_info", length = 500)
    private String additionalInfo;

    @Column(name = "previous_hash", length = 64)
    private String previousHash;

    @Column(name = "current_hash", length = 64)
    private String currentHash;
}
