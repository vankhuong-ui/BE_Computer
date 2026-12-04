package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.repository.WebNotificationRepository;
import com.example.MyProject.AUTH.service.impl.WebNotificationServiceImpl;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class WebNotificationServiceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deleteNotificationDeletesOwnedNotificationOnly() {
        WebNotificationRepository repo = mock(WebNotificationRepository.class);
        WebNotificationServiceImpl service = new WebNotificationServiceImpl(repo, mock(AccountRepository.class));
        authenticateAs(7L, "user@hkcomputer.vn", "USER");
        when(repo.deleteByIdAndAccountId(42L, 7L)).thenReturn(1);

        service.deleteNotification(42L);

        verify(repo).deleteByIdAndAccountId(42L, 7L);
    }

    @Test
    void deleteNotificationRejectsForeignOrMissingNotification() {
        WebNotificationRepository repo = mock(WebNotificationRepository.class);
        WebNotificationServiceImpl service = new WebNotificationServiceImpl(repo, mock(AccountRepository.class));
        authenticateAs(7L, "user@hkcomputer.vn", "USER");
        when(repo.deleteByIdAndAccountId(99L, 7L)).thenReturn(0);

        assertThatThrownBy(() -> service.deleteNotification(99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không tồn tại");
    }

    @Test
    void deleteAllNotificationsClearsOnlyCurrentAccountRows() {
        WebNotificationRepository repo = mock(WebNotificationRepository.class);
        WebNotificationServiceImpl service = new WebNotificationServiceImpl(repo, mock(AccountRepository.class));
        authenticateAs(15L, "admin@hkcomputer.vn", "ADMIN");

        service.deleteAllNotifications();

        verify(repo).deleteAllByAccountId(15L);
    }

    private void authenticateAs(Long id, String gmail, String role) {
        Account acc = new Account();
        acc.setId(id);
        acc.setGmail(gmail);
        acc.setRole(role);
        acc.setEnabled(true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(acc, null, acc.getAuthorities())
        );
    }
}
