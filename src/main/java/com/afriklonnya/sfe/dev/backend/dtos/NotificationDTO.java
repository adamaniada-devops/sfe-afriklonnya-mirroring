package com.afriklonnya.sfe.dev.backend.dtos;

import com.afriklonnya.sfe.dev.backend.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

public class NotificationDTO {

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationResponse {
        private UUID id;
        private NotificationType type;
        private String title;
        private String message;
        private UUID entityId;
        private Instant createdAt;
        private Instant readAt;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnreadCountResponse {
        private long unread;
    }
}
