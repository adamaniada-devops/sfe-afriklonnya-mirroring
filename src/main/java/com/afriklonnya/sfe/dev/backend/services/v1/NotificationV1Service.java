package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.NotificationDTO.NotificationResponse;
import com.afriklonnya.sfe.dev.backend.dtos.NotificationDTO.UnreadCountResponse;
import com.afriklonnya.sfe.dev.backend.entities.Notification;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import com.afriklonnya.sfe.dev.backend.repositories.NotificationRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Création, persistance et diffusion temps réel des notifications.
 * <p>
 * Chaque notification est enregistrée en base puis poussée sur la file personnelle
 * {@code /user/queue/notifications} une fois la transaction validée. Si le client est
 * hors ligne, il récupère les notifications non lues via l'API REST.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationV1Service {

    /** Destination STOMP personnelle (préfixée par /user côté client). */
    public static final String USER_QUEUE = "/queue/notifications";

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Notifie un utilisateur. Si {@code dedupKey} est renseigné et qu'une notification
     * identique existe déjà pour cet utilisateur, rien n'est envoyé (idempotence).
     *
     * @return {@code true} si la notification a été créée
     */
    @Transactional
    public boolean notifyUser(User recipient, Taxpayer taxpayer, NotificationType type,
                              String title, String message, UUID entityId, String dedupKey) {
        if (recipient == null) {
            return false;
        }
        if (dedupKey != null && notificationRepository.existsByRecipientIdAndDedupKey(recipient.getId(), dedupKey)) {
            return false;
        }

        Notification saved = notificationRepository.save(Notification.builder()
                .recipient(recipient)
                .taxpayer(taxpayer)
                .type(type)
                .title(title)
                .message(message)
                .entityId(entityId)
                .dedupKey(dedupKey)
                .build());

        pushAfterCommit(recipient.getUsername(), toResponse(saved));
        return true;
    }

    /**
     * Notifie tous les détenteurs d'une permission dans un contribuable, sauf l'auteur
     * de l'action (séparation des tâches : un utilisateur ne valide pas sa propre facture).
     */
    @Transactional
    public int notifyPermissionHolders(UUID taxpayerId, String permissionName, String excludedUsername,
                                       Taxpayer taxpayer, NotificationType type,
                                       String title, String message, UUID entityId) {
        List<User> recipients = userRepository.findActiveUsersByTaxpayerAndPermission(taxpayerId, permissionName);
        int count = 0;
        for (User recipient : recipients) {
            if (excludedUsername != null && excludedUsername.equals(recipient.getUsername())) {
                continue;
            }
            if (notifyUser(recipient, taxpayer, type, title, message, entityId, null)) {
                count++;
            }
        }
        return count;
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(String username, Integer page, Integer size) {
        Pageable pageable = PageRequest.of(
                page == null ? 0 : Math.max(page, 0),
                size == null ? 20 : Math.min(Math.max(size, 1), 100));
        return notificationRepository.findByRecipientUsernameOrderByCreatedAtDesc(username, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(String username) {
        return new UnreadCountResponse(notificationRepository.countByRecipientUsernameAndReadAtIsNull(username));
    }

    @Transactional
    public NotificationResponse markAsRead(UUID id, String username) {
        Notification notification = notificationRepository.findById(id)
                .filter(n -> n.getRecipient().getUsername().equals(username))
                .orElseThrow(() -> new EntityNotFoundException("Notification introuvable : " + id));
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
        }
        return toResponse(notification);
    }

    @Transactional
    public int markAllAsRead(String username) {
        return notificationRepository.markAllAsRead(username, Instant.now());
    }

    private void pushAfterCommit(String username, NotificationResponse payload) {
        Runnable push = () -> {
            try {
                messagingTemplate.convertAndSendToUser(username, USER_QUEUE, payload);
            } catch (RuntimeException e) {
                // La notification est persistée : un échec de diffusion ne doit pas annuler l'action métier
                log.warn("Diffusion WebSocket impossible pour {} : {}", username, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    push.run();
                }
            });
        } else {
            push.run();
        }
    }

    private NotificationResponse toResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .entityId(n.getEntityId())
                .createdAt(n.getCreatedAt())
                .readAt(n.getReadAt())
                .build();
    }
}
