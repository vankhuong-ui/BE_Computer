package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.controller.AccountController;
import com.example.MyProject.AUTH.dto.auth.request.AccountRequest;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.RefreshToken;
import com.example.MyProject.AUTH.mapper.AccountMapper;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.security.jwt.JwtService;
import com.example.MyProject.AUTH.security.service.EmailVerificationService;
import com.example.MyProject.AUTH.security.service.RefreshTokenService;
import com.example.MyProject.AUTH.service.impl.AccountServiceImpl;
import com.example.MyProject.common.BrevoEmailClient;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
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
    @Mock private StringRedisTemplate stringRedisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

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

    @Test
    void accountAdminCannotDisableTheirOwnAccount() {
        Account admin = account(7L, "admin@hkcomputer.vn", "ADMIN", true);
        when(accountRepository.findById(7L)).thenReturn(Optional.of(admin));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));

        try {
            assertThatThrownBy(() -> accountService().changeAccountStatus(7L, false))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("tự vô hiệu hóa");
            verify(accountRepository, never()).save(admin);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void accountAdminCannotDisableTheLastActiveAdministrator() {
        Account currentAdmin = account(7L, "admin@hkcomputer.vn", "ADMIN", true);
        Account targetAdmin = account(8L, "other-admin@hkcomputer.vn", "ROLE_ADMIN", true);
        when(accountRepository.findById(8L)).thenReturn(Optional.of(targetAdmin));
        when(accountRepository.findByEnabledTrueAndRoleContainingIgnoreCaseOrderByIdAsc("ADMIN"))
                .thenReturn(java.util.List.of(targetAdmin));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(currentAdmin, null, currentAdmin.getAuthorities()));

        try {
            assertThatThrownBy(() -> accountService().changeAccountStatus(8L, false))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("cuối cùng");
            verify(accountRepository, never()).save(targetAdmin);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void chatbotRateLimitFailsClosedWhenRedisIsUnavailable() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("rl:chat:ip:hashed")).thenThrow(new IllegalStateException("Redis down"));
        RedisRateLimiterService limiter = new RedisRateLimiterService(stringRedisTemplate);

        assertThat(limiter.allowRequestFailClosed("chat:ip:hashed", 60, java.time.Duration.ofMinutes(1))).isFalse();
        assertThat(limiter.allowRequest("chat:ip:hashed", 60, java.time.Duration.ofMinutes(1))).isTrue();
    }

    @Test
    void registerClearsAnyPrepopulatedIdAndEnforcesUserRole() {
        AccountRequest req = new AccountRequest("Khách mới", "newuser@hkcomputer.vn", "StrongPass123");
        Account mapped = new Account();
        mapped.setId(1L); // simulate malicious mass-assigned ID
        mapped.setAccountname("Khách mới");
        mapped.setGmail("newuser@hkcomputer.vn");
        mapped.setRole("ADMIN");
        mapped.setGoogleid("spoof-google-id");

        when(accountMapper.toEntity(req)).thenReturn(mapped);
        when(accountRepository.existsBygmail("newuser@hkcomputer.vn")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("hashed-pw");

        accountService().create(req);

        assertThat(mapped.getId()).isNull();
        assertThat(mapped.getGoogleid()).isNull();
        assertThat(mapped.getRole()).isEqualTo("USER");
        assertThat(mapped.isEnabled()).isFalse();
        verify(accountRepository).save(mapped);
    }

    @Test
    void jwtValidateTokenCrossChecksClaimAccountIdAgainstDatabaseAccount() {
        JwtService realJwtService = new JwtService();
        String base64Secret = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef0123456789abcdef".getBytes());
        ReflectionTestUtils.setField(realJwtService, "secret", base64Secret);
        ReflectionTestUtils.setField(realJwtService, "expiration", 900_000L);

        Account originalAccount = account(10L, "same@hkcomputer.vn", "USER", true);
        String token = realJwtService.generateToken(originalAccount);

        assertThat(realJwtService.validateToken(token, originalAccount)).isTrue();

        Account recreatedAccountSameEmail = account(99L, "same@hkcomputer.vn", "USER", true);
        assertThat(realJwtService.validateToken(token, recreatedAccountSameEmail)).isFalse();
    }

    @Test
    void securityUtilsRejectsNonAccountSessionPrincipalsWith401Exception() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("transient-oauth2-principal", null, List.of()));
        try {
            assertThatThrownBy(SecurityUtils::requireCurrentAccount)
                    .isInstanceOf(InsufficientAuthenticationException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private AccountServiceImpl accountService() {
        return new AccountServiceImpl(
                accountRepository, accountMapper, passwordEncoder,
                new EmailVerificationService(redisOtpService, brevoEmailClient),
                refreshTokenService, jwtService, rateLimiterService, authenticationManager
        );
    }

    private Account account(Long id, String gmail, String role, boolean enabled) {
        Account account = new Account();
        account.setId(id);
        account.setGmail(gmail);
        account.setRole(role);
        account.setEnabled(enabled);
        return account;
    }
}
