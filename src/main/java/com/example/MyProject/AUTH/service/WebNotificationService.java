package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.dto.notification.NotificationFeedResponse;

public interface WebNotificationService {
    void notifyAccount(Long accountId, String type, String title, String message, String targetUrl);
    void notifyAdmins(String type, String title, String message, String targetUrl);
    NotificationFeedResponse getMyNotifications(int page, int size);
    void markAsRead(Long notificationId);
    void markAllAsRead();
    void deleteNotification(Long notificationId);
    void deleteAllNotifications();
}
