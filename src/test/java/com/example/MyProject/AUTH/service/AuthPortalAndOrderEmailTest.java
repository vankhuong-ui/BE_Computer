package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.dto.auth.request.LoginRequest;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.AUTH.mapper.AccountMapper;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.security.jwt.JwtService;
import com.example.MyProject.AUTH.security.service.EmailVerificationService;
import com.example.MyProject.AUTH.security.service.RefreshTokenService;
import com.example.MyProject.AUTH.service.impl.AccountServiceImpl;
import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.service.OrderNotificationService;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.common.BrevoEmailClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthPortalAndOrderEmailTest {

    @Mock private AccountRepository accountRepository;
    @Mock private AccountMapper accountMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailVerificationService emailVerificationService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private JwtService jwtService;
    @Mock private RedisRateLimiterService rateLimiterService;
    @Mock private AuthenticationManager authenticationManager;

    @Mock private OrdersRepository ordersRepository;
    @Mock private BrevoEmailClient brevoEmailClient;

    @Test
    void crossPortalLoginIsRejectedWithGenericErrorBeforeIssuingAnyToken() {
        AccountServiceImpl accountService = new AccountServiceImpl(
                accountRepository, accountMapper, passwordEncoder, emailVerificationService,
                refreshTokenService, jwtService, rateLimiterService, authenticationManager
        );
        when(rateLimiterService.allowRequest(anyString(), anyInt(), any(Duration.class))).thenReturn(true);

        Account admin = new Account();
        admin.setId(1L);
        admin.setGmail("admin@hk.vn");
        admin.setRole("ADMIN");
        admin.setEnabled(true);

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));

        assertThatThrownBy(() -> accountService.authenticateAndCreateSession(
                new LoginRequest("admin@hk.vn", "secret", "CUSTOMER")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Email hoặc mật khẩu không chính xác");

        verify(refreshTokenService, never()).createRefreshToken(any());

        Account customer = new Account();
        customer.setId(2L);
        customer.setGmail("user@hk.vn");
        customer.setRole("USER");
        customer.setEnabled(true);

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(customer, null, customer.getAuthorities()));

        assertThatThrownBy(() -> accountService.authenticateAndCreateSession(
                new LoginRequest("user@hk.vn", "secret", "ADMIN")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Email hoặc mật khẩu không chính xác");

        verify(refreshTokenService, never()).createRefreshToken(any());
    }

    @Test
    void loginSessionIncludesDirectAccessTokenForCookieRestrictedBrowsers() {
        AccountServiceImpl accountService = new AccountServiceImpl(
                accountRepository, accountMapper, passwordEncoder, emailVerificationService,
                refreshTokenService, jwtService, rateLimiterService, authenticationManager
        );
        when(rateLimiterService.allowRequest(anyString(), anyInt(), any(Duration.class))).thenReturn(true);

        Account admin = new Account();
        admin.setId(1L);
        admin.setGmail("admin@hk.vn");
        admin.setAccountname("Admin");
        admin.setRole("ADMIN");
        admin.setEnabled(true);

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        com.example.MyProject.AUTH.entity.RefreshToken rt = new com.example.MyProject.AUTH.entity.RefreshToken();
        rt.setToken("rt-123");
        when(refreshTokenService.createRefreshToken(1L)).thenReturn(rt);
        when(jwtService.generateToken(admin)).thenReturn("jwt-direct-123");
        when(accountMapper.toResponse(admin))
                .thenReturn(new com.example.MyProject.AUTH.dto.auth.response.AccountResponse(1L, "Admin", "admin@hk.vn", "ADMIN", true));

        var session = accountService.authenticateAndCreateSession(new LoginRequest("admin@hk.vn", "secret", ""));
        assertThat(session.accessToken()).isEqualTo("jwt-direct-123");
        assertThat(session.refreshToken()).isEqualTo("rt-123");
        assertThat(session.account().role()).isEqualTo("ADMIN");
    }

    @Test
    void orderNotificationSendsCreatedAndPaidEmailsWithFullSerialRange() {
        OrderNotificationService notificationService = new OrderNotificationService(ordersRepository, brevoEmailClient);
        when(brevoEmailClient.isConfigured()).thenReturn(true);

        Account acc = new Account();
        acc.setId(7L);
        acc.setGmail("khach@gmail.com");

        Useraddresses ua = new Useraddresses();
        ua.setAccount(acc);

        Products laptop = new Products();
        laptop.setId(5L);
        laptop.setNameProduct("Laptop Asus Vivobook 15");

        OrderItem item = new OrderItem();
        item.setProducts(laptop);
        item.setQuantity(3);
        item.setPrice(new BigDecimal("15000000"));

        Orders order = new Orders();
        order.setId(10L);
        order.setUseraddresses(ua);
        order.setReceiverName("Nguyễn Văn A");
        order.setFulfillmentType("HOME_DELIVERY");
        order.setTotalAmount(new BigDecimal("45000000"));
        order.setOrderItems(List.of(item));

        when(ordersRepository.findByIdWithDetails(10L)).thenReturn(Optional.of(order));

        notificationService.sendOrderCreatedEmailAsync(10L);
        ArgumentCaptor<String> createdBody = ArgumentCaptor.forClass(String.class);
        verify(brevoEmailClient).sendTextEmail(
                eq("khach@gmail.com"),
                eq("[HK COMPUTER] Xác nhận tiếp nhận đơn hàng #DH10"),
                createdBody.capture()
        );
        assertThat(createdBody.getValue()).contains("#DH10").contains("/don-hang");

        notificationService.sendOrderPaidEmailAsync(10L, "SEPAY");
        ArgumentCaptor<String> paidBody = ArgumentCaptor.forClass(String.class);
        verify(brevoEmailClient).sendTextEmail(
                eq("khach@gmail.com"),
                eq("[HK COMPUTER] Xác nhận thanh toán & Kích hoạt bảo hành đơn #DH10"),
                paidBody.capture()
        );
        assertThat(paidBody.getValue())
                .contains("BH-10-5-1 đến BH-10-5-3")
                .contains("/bao-hanh");
    }
}
