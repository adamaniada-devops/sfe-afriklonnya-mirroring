package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.NotificationDTO.NotificationResponse;
import com.afriklonnya.sfe.dev.backend.dtos.NotificationDTO.UnreadCountResponse;
import com.afriklonnya.sfe.dev.backend.services.v1.NotificationV1Service;
import com.afriklonnya.sfe.dev.backend.utils.UserUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "Notifications de l'utilisateur connecté (workflow factures, licences)")
public class NotificationV1Controller {

    private final NotificationV1Service notificationService;
    private final UserUtils userUtils;

    @GetMapping
    @Operation(summary = "Lister mes notifications (paginé, plus récentes en premier)")
    public ResponseEntity<Page<NotificationResponse>> getMyNotifications(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(notificationService.getMyNotifications(currentUsername(), page, size));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Nombre de notifications non lues")
    public ResponseEntity<UnreadCountResponse> getUnreadCount() {
        return ResponseEntity.ok(notificationService.getUnreadCount(currentUsername()));
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "Marquer une notification comme lue")
    public ResponseEntity<NotificationResponse> markAsRead(@PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.markAsRead(id, currentUsername()));
    }

    @PutMapping("/read-all")
    @Operation(summary = "Marquer toutes mes notifications comme lues")
    public ResponseEntity<Map<String, Integer>> markAllAsRead() {
        return ResponseEntity.ok(Map.of("updated", notificationService.markAllAsRead(currentUsername())));
    }

    private String currentUsername() {
        return userUtils.getCurrentUserUsername();
    }
}
