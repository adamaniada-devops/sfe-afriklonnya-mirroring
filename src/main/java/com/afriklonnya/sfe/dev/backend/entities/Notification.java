package com.afriklonnya.sfe.dev.backend.entities;

import com.afriklonnya.sfe.dev.backend.entities.commons.IdentifiableEntity;
import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;

import java.time.Instant;
import java.util.UUID;

/**
 * Notification persistée pour un utilisateur.
 * <p>
 * Elle est d'abord enregistrée (source de vérité : survit à une déconnexion ou à un
 * redémarrage), puis poussée en temps réel via WebSocket. Le {@code dedupKey} empêche
 * l'envoi en double d'un même rappel (ex. seuil J-30 d'une licence).
 */
@Entity
@Table(name = "sfe_notifications", indexes = {
    @Index(columnList = "recipient_id, read_at"),
    @Index(columnList = "recipient_id, created_at")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_notification_recipient_dedup", columnNames = {"recipient_id", "dedup_key"})
})
@SQLDelete(sql = "UPDATE sfe_notifications SET is_deleted = true WHERE id = ?")
@Where(clause = "is_deleted = false")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Notification extends IdentifiableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxpayer_id")
    private Taxpayer taxpayer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    /** Identifiant de l'entité concernée (facture, licence…). */
    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "dedup_key", length = 150)
    private String dedupKey;

    @Column(name = "read_at")
    private Instant readAt;
}
