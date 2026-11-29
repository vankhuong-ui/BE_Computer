package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.dto.notification.NotificationFeedResponse;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.WebNotification;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.repository.WebNotificationRepository;
import com.example.MyProject.AUTH.service.impl.WebNotificationServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebNotificationServiceTest {

    @Mock private WebNotificationRepository notificationRepository;
    @Mock private AccountRepository accountRepository;

    private WebNotificationService service;

    @BeforeEach
    void setUp() {
        service = new WebNotificationServiceImpl(notificationRepository, accountRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void notifyAccountAndFetchFeedWithUnreadCountWorkAccurately() {
        Account user = new Account();
        user.setId(5L);
        user.setGmail("khachhang@hkcomputer.vn");
        user.setRole("USER");

        when(accountRepository.findById(5L)).thenReturn(Optional.of(user));
        when(notificationRepository.save(any(WebNotification.class))).thenAnswer(inv -> {
            WebNotification n = inv.getArgument(0);
            n.setId(99L);
            return n;
        });

        service.notifyAccount(5L, "PAYMENT", "Thanh toán thành công #DH12", "Đã nhận 8.990.000₫ qua SePay.", "order.html");
        verify(notificationRepository).save(any(WebNotification.class));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities())
        );

        WebNotification sample = WebNotification.builder()
                .id(99L).account(user).type("PAYMENT")
                .title("Thanh toán thành công #DH12")
                .message("Đã nhận 8.990.000₫ qua SePay.")
                .targetUrl("order.html")
                .read(false)
                .createdAt(LocalDateTime.now())
                .build();

        when(notificationRepository.findByAccount_IdOrderByCreatedAtDesc(eq(5L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sample)));
        when(notificationRepository.countByAccount_IdAndReadFalse(5L)).thenReturn(1L);

        NotificationFeedResponse feed = service.getMyNotifications(0, 15);
        assertThat(feed.unreadCount()).isEqualTo(1L);
        assertThat(feed.items()).hasSize(1);
        assertThat(feed.items().get(0).type()).isEqualTo("PAYMENT");
    }
}
