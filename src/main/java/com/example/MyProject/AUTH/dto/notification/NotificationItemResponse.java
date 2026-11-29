package com.example.MyProject.AUTH.dto.notification;

import java.time.LocalDateTime;

public record NotificationItemResponse(
        Long id,
        String type,
        String title,
        String message,
        String targetUrl,
        boolean isRead,
        LocalDateTime createdAt
) {
}
