package com.example.MyProject.AUTH.dto.notification;

import java.util.List;

public record NotificationFeedResponse(
        long unreadCount,
        int page,
        int size,
        int totalPages,
        long totalElements,
        List<NotificationItemResponse> items
) {
}
