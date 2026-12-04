package com.example.MyProject.AUTH.service.impl;

import com.example.MyProject.AUTH.dto.notification.NotificationFeedResponse;
import com.example.MyProject.AUTH.dto.notification.NotificationItemResponse;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.WebNotification;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.repository.WebNotificationRepository;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class WebNotificationServiceImpl implements WebNotificationService {

    private final WebNotificationRepository notificationRepository;
    private final AccountRepository accountRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @Autowired
    public WebNotificationServiceImpl(
            WebNotificationRepository notificationRepository,
            AccountRepository accountRepository,
            @Autowired(required = false) SimpMessagingTemplate messagingTemplate
    ) {
        this.notificationRepository = notificationRepository;
        this.accountRepository = accountRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public WebNotificationServiceImpl(
            WebNotificationRepository notificationRepository,
            AccountRepository accountRepository
    ) {
        this(notificationRepository, accountRepository, null);
    }

    @Override
    @Transactional
    public void notifyAccount(Long accountId, String type, String title, String message, String targetUrl) {
        if (accountId == null || title == null || title.isBlank() || message == null || message.isBlank()) {
            return;
        }
        try {
            Account account = accountRepository.findById(accountId).orElse(null);
            if (account == null) return;

            WebNotification saved = notificationRepository.save(WebNotification.builder()
                    .account(account)
                    .type(type != null ? type.toUpperCase() : "SYSTEM")
                    .title(title.trim())
                    .message(message.trim())
                    .targetUrl(targetUrl)
                    .read(false)
                    .createdAt(LocalDateTime.now())
                    .build());

            afterNotificationSaved(account.getId(), saved);
        } catch (Exception e) {
            log.warn("Could not save notification for account #{}: {}", accountId, e.getMessage());
        }
    }

    @Override
    @Transactional
    public void notifyAdmins(String type, String title, String message, String targetUrl) {
        if (title == null || title.isBlank() || message == null || message.isBlank()) {
            return;
        }
        try {
            List<Account> admins = accountRepository.findByRoleContainingIgnoreCase("ADMIN");
            for (Account admin : admins) {
                WebNotification saved = notificationRepository.save(WebNotification.builder()
                        .account(admin)
                        .type(type != null ? type.toUpperCase() : "SYSTEM")
                        .title(title.trim())
                        .message(message.trim())
                        .targetUrl(targetUrl)
                        .read(false)
                        .createdAt(LocalDateTime.now())
                        .build());
                afterNotificationSaved(admin.getId(), saved);
            }
        } catch (Exception e) {
            log.warn("Could not save admin notification: {}", e.getMessage());
        }
    }

    protected void afterNotificationSaved(Long accountId, WebNotification saved) {
        if (messagingTemplate == null || accountId == null || saved == null) {
            return;
        }
        try {
            // Send only a lightweight signal (no PII on public STOMP broker); client fetches full details via JWT REST API
            Object signalPayload = Map.of(
                    "event", "NEW_NOTIFICATION",
                    "type", saved.getType() != null ? saved.getType() : "SYSTEM",
                    "notificationId", saved.getId() != null ? saved.getId() : 0L
            );
            messagingTemplate.convertAndSend("/topic/notifications/user-" + accountId, signalPayload);
        } catch (Exception e) {
            log.debug("WebSocket notification ping skipped for account #{}: {}", accountId, e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationFeedResponse getMyNotifications(int page, int size) {
        Account current = requireCurrentAccount();
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));

        Page<WebNotification> pageRes = notificationRepository.findByAccount_IdOrderByCreatedAtDesc(
                current.getId(), PageRequest.of(safePage, safeSize)
        );
        long unreadCount = notificationRepository.countByAccount_IdAndReadFalse(current.getId());

        List<NotificationItemResponse> items = pageRes.getContent().stream()
                .map(n -> new NotificationItemResponse(
                        n.getId(),
                        n.getType(),
                        n.getTitle(),
                        n.getMessage(),
                        n.getTargetUrl(),
                        n.isRead(),
                        n.getCreatedAt()
                ))
                .toList();

        return new NotificationFeedResponse(
                unreadCount,
                safePage,
                safeSize,
                pageRes.getTotalPages(),
                pageRes.getTotalElements(),
                items
        );
    }

    @Override
    @Transactional
    public void markAsRead(Long notificationId) {
        Account current = requireCurrentAccount();
        WebNotification notif = notificationRepository.findByIdAndAccount_Id(notificationId, current.getId())
                .orElseThrow(() -> new BusinessException("Không tìm thấy thông báo"));
        if (!notif.isRead()) {
            notif.setRead(true);
            notificationRepository.save(notif);
        }
    }

    @Override
    @Transactional
    public void markAllAsRead() {
        Account current = requireCurrentAccount();
        notificationRepository.markAllReadByAccountId(current.getId());
    }

    @Override
    @Transactional
    public void deleteNotification(Long notificationId) {
        if (notificationId == null) {
            throw new BusinessException("Mã thông báo không hợp lệ");
        }
        Account current = requireCurrentAccount();
        int deleted = notificationRepository.deleteByIdAndAccountId(notificationId, current.getId());
        if (deleted == 0) {
            throw new BusinessException("Thông báo không tồn tại hoặc không thuộc tài khoản của bạn");
        }
    }

    @Override
    @Transactional
    public void deleteAllNotifications() {
        Account current = requireCurrentAccount();
        notificationRepository.deleteAllByAccountId(current.getId());
    }

    private Account requireCurrentAccount() {
        return SecurityUtils.requireCurrentAccount();
    }
}
