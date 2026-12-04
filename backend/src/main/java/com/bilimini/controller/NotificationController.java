package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return notificationService.list(user, page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Object> unreadCount(@CurrentUser User user) {
        return Map.of("count", notificationService.unreadCount(user));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markRead(
            @PathVariable Long id,
            @CurrentUser User user) {
        notificationService.markRead(user, id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Void> markAllRead(@CurrentUser User user) {
        notificationService.markAllRead(user);
        return ResponseEntity.noContent().build();
    }
}
