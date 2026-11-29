package com.example.MyProject.AUTH.controller;

import com.example.MyProject.AUTH.dto.notification.NotificationFeedResponse;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/notifications")
public class NotificationController extends BaseController {

    private final WebNotificationService webNotificationService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<NotificationFeedResponse> getMyNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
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
}
