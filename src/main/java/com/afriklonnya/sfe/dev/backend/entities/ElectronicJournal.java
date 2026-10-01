package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Journal électronique inaltérable (append-only).
 *
 * <p>Conforme aux spécifications SFE §2.23 et Arrêté N°2025-0047 Art.23.</p>
 *
 * <p><b>Règles d'inaltérabilité :</b></p>
 * <ul>
 *   <li><b>Append-only</b> : aucune mise à jour n'est autorisée. Toute tentative
 *       d'UPDATE déclenche une {@link IllegalStateException} (voir {@link #preventUpdate()}).</li>
 *   <li><b>Timestamp figé</b> : {@code eventTimestamp} est fourni explicitement par
 *       {@code} et n'est jamais écrasé par
 *       Hibernate. C'est ce timestamp qui sert au calcul de {@code currentHash},
 *       donc il doit être identique au moment de la persistance et au moment de la
 *       vérification d'intégrité ({@code verifyChainIntegrity}).</li>
 *   <li><b>Chaînage</b> : {@code previousHash} pointe sur le {@code currentHash}
 *       de l'entrée précédente ; la première entrée pointe sur {@code "GENESIS"}.</li>
 * </ul>
 *
 * <p><b>⚠️ Correctif v1.0.2 :</b> suppression de {@code @CreationTimestamp} sur
 * {@code eventTimestamp}. Sans ce correctif, Hibernate générait un timestamp au
 * flush, différent de celui utilisé pour le hash → {@code verifyChainIntegrity()}
 * retournait systématiquement {@code false}.</p>
 */
@Entity
@Table(name = "sfe_electronic_journal",
        indexes = {
            // === Index simples ===
            @Index(name = "idx_ej_event_timestamp", columnList = "event_timestamp"),
            @Index(name = "idx_ej_user_id",         columnList = "user_id"),
            @Index(name = "idx_ej_event_type",      columnList = "event_type"),
            @Index(name = "idx_ej_entity_type",     columnList = "entity_type"),
            @Index(name = "idx_ej_invoice_number",  columnList = "invoice_number"),
            @Index(name = "idx_ej_entity_id",       columnList = "entity_id"),

            // === Index composites ===
            @Index(name = "idx_ej_user_date",       columnList = "user_id, event_timestamp"),
            @Index(name = "idx_ej_event_date",      columnList = "event_type, event_timestamp"),
            @Index(name = "idx_ej_entity_date",     columnList = "entity_type, event_timestamp"),
            @Index(name = "idx_ej_invoice_date",    columnList = "invoice_number, event_timestamp")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ElectronicJournal extends IdentifiableEntity {

    /**
     * Date et heure de l'événement, fournies explicitement par le service
     * {@code ElectronicJournalV1Service.prepareEntry}.
     *
     * <p>⚠️ Pas de {@code @CreationTimestamp} : la valeur est figée AVANT
     * l'insertion et ne doit PAS être modifiée par Hibernate, sinon le hash
     * calculé ne correspond plus au hash stocké.</p>
     *
     * <p>{@code updatable = false} garantit qu'Hibernate ne l'inclut pas dans
     * les UPDATE (défense en profondeur, cohérente avec l'append-only).</p>
     */
    @Column(name = "event_timestamp", nullable = false, updatable = false)
    private Instant eventTimestamp;

    @Column(name = "user_id", length = 50, nullable = false, updatable = false)
    private String userId;

    @Column(name = "event_type", length = 30, nullable = false, updatable = false)
    private String eventType;

    @Column(name = "entity_type", length = 50, updatable = false)
    private String entityType;

    /**
     * Identifiant de l'entité concernée par l'événement.
     * Stocké en UUID natif (portable PostgreSQL / H2 / autres SGBD).
     */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "entity_id", updatable = false)
    private UUID entityId;

    @Column(name = "data_snapshot", columnDefinition = "TEXT", nullable = false, updatable = false)
    private String dataSnapshot;

    @Column(name = "invoice_number", length = 50, updatable = false)
    private String invoiceNumber;

    @Column(name = "security_hash", length = 256, updatable = false)
    private String securityHash;

    @Column(name = "source_ip", length = 45, updatable = false)
    private String sourceIp;

    @Column(name = "additional_info", length = 500, updatable = false)
    private String additionalInfo;

    @Column(name = "previous_hash", length = 64, updatable = false)
    private String previousHash;

    @Column(name = "current_hash", length = 64, nullable = false, updatable = false)
    private String currentHash;

    /**
     * Interdit toute modification d'une entrée du journal.
     *
     * <p>Le journal est strictement <b>append-only</b> : on ne met jamais à jour
     * une entrée, on en ajoute une nouvelle. Ce garde-fou est une exigence
     * d'inaltérabilité (Arrêté 2025-0047, Article 23).</p>
     *
     * <p>Note : {@code updatable = false} sur toutes les colonnes empêche déjà
     * Hibernate de générer des UPDATE. Cette méthode est une défense en profondeur
     * au cas où un développeur ferait un {@code save()} sur une entité déjà
     * persistée (ce qui déclencherait un {@code merge}).</p>
     *
     * @throws IllegalStateException systématiquement
     */
    @PreUpdate
    @PreRemove
    public void preventUpdate() {
        throw new IllegalStateException(
                "Le journal électronique est inaltérable (append-only) : "
                        + "aucune mise à jour ni suppression n'est autorisée. "
                        + "Entrée id = " + getId());
    }
}
