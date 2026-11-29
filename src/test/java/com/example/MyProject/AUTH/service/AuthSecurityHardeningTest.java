package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.controller.AccountController;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.RefreshToken;
import com.example.MyProject.AUTH.mapper.AccountMapper;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.security.jwt.JwtService;
import com.example.MyProject.AUTH.security.service.EmailVerificationService;
import com.example.MyProject.AUTH.security.service.RefreshTokenService;
import com.example.MyProject.AUTH.service.impl.AccountServiceImpl;
import com.example.MyProject.common.BrevoEmailClient;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthSecurityHardeningTest {

    @Mock private RedisOtpService redisOtpService;
    @Mock private BrevoEmailClient brevoEmailClient;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountMapper accountMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private JwtService jwtService;
    @Mock private RedisRateLimiterService rateLimiterService;
    @Mock private AuthenticationManager authenticationManager;

    @Test
    void otpVerificationLocksOutAndDestroysOtpAfterFiveFailedAttempts() {
        EmailVerificationService otpService = new EmailVerificationService(redisOtpService, brevoEmailClient);
        when(redisOtpService.getOtp("user@hkcomputer.vn")).thenReturn("654321");

        AtomicLong counter = new AtomicLong(0);
        when(redisOtpService.incrementAttempts("user@hkcomputer.vn"))
                .thenAnswer(inv -> counter.incrementAndGet());

        for (int i = 1; i <= 4; i++) {
            assertThat(otpService.verifyOtp("user@hkcomputer.vn", "000000")).isFalse();
        }

        assertThatThrownBy(() -> otpService.verifyOtp("user@hkcomputer.vn", "000000"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("5 lần");

        verify(redisOtpService).deleteOtp("user@hkcomputer.vn");
    }

    @Test
    void refreshAccessTokenRejectsDisabledAccountAndRevokesStoredTokens() {
        EmailVerificationService otpService = new EmailVerificationService(redisOtpService, brevoEmailClient);
        AccountServiceImpl accountService = new AccountServiceImpl(
                accountRepository, accountMapper, passwordEncoder, otpService,
                refreshTokenService, jwtService, rateLimiterService, authenticationManager
        );

        Account banned = new Account();
        banned.setId(9L);
        banned.setGmail("banned@hkcomputer.vn");
        banned.setEnabled(false);

        RefreshToken rt = RefreshToken.builder()
                .account(banned)
                .token("rt-123")
                .expiryDate(Instant.now().plusSeconds(3600))
                .revoked(false)
                .build();

        when(refreshTokenService.finByToken("rt-123")).thenReturn(Optional.of(rt));
        when(refreshTokenService.verifyExpiration(rt)).thenReturn(rt);

        assertThatThrownBy(() -> accountService.refreshAccessToken("rt-123"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("vô hiệu hóa");

        verify(refreshTokenService).revokeAllAcoountToken(9L);
    }

    @Test
    void refreshTokenEndpointRejectsUntrustedCrossSiteOrigin() {
        AccountController controller = new AccountController(null);
        MockHttpServletRequest evilReq = new MockHttpServletRequest();
        evilReq.addHeader("Origin", "https://evil-attacker.example.com");

        assertThatThrownBy(() -> controller.refreshToken("rt-123", evilReq))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Origin");
    }
}
