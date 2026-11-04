package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientUsernameOrderByCreatedAtDesc(String username, Pageable pageable);

    long countByRecipientUsernameAndReadAtIsNull(String username);

    boolean existsByRecipientIdAndDedupKey(UUID recipientId, String dedupKey);

    @Modifying
    @Query("""
            UPDATE Notification n SET n.readAt = :now
            WHERE n.recipient.username = :username AND n.readAt IS NULL
            """)
    int markAllAsRead(@Param("username") String username, @Param("now") Instant now);
}
