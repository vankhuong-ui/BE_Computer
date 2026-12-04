package com.example.MyProject.AUTH.controller;

import com.example.MyProject.AUTH.dto.notification.NotificationFeedResponse;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/notifications")
public class NotificationController extends BaseController {

    private final WebNotificationService webNotificationService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<NotificationFeedResponse> getMyNotifications(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "15") int size
    ) {
        return successDataResponse(
                "Lấy thông báo thành công",
                webNotificationService.getMyNotifications(page, size)
        );
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<String> markRead(@PathVariable("id") Long id) {
        webNotificationService.markAsRead(id);
        return successResponse("Đã đánh dấu đã đọc");
    }

    @PatchMapping("/read-all")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<String> markAllRead() {
        webNotificationService.markAllAsRead();
        return successResponse("Đã đánh dấu đọc tất cả thông báo");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<String> deleteNotification(@PathVariable("id") Long id) {
        webNotificationService.deleteNotification(id);
        return successResponse("Đã xóa thông báo");
    }

    @DeleteMapping
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<String> deleteAllNotifications() {
        webNotificationService.deleteAllNotifications();
        return successResponse("Đã xóa toàn bộ thông báo");
    }
}
