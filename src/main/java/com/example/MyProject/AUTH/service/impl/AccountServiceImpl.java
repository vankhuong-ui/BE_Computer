package com.example.MyProject.AUTH.service.impl;

import com.example.MyProject.AUTH.dto.auth.request.AccountRequest;
import com.example.MyProject.AUTH.dto.auth.request.LoginRequest;
import com.example.MyProject.AUTH.dto.auth.response.AccountResponse;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.RefreshToken;
import com.example.MyProject.AUTH.mapper.AccountMapper;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.security.jwt.JwtService;
import com.example.MyProject.AUTH.security.service.EmailVerificationService;
import com.example.MyProject.AUTH.security.service.RefreshTokenService;
import com.example.MyProject.AUTH.service.AccountService;
import com.example.MyProject.AUTH.service.RedisRateLimiterService;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService emailVerificationService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final RedisRateLimiterService rateLimiterService;
    @Lazy
    private final AuthenticationManager authenticationManager;

    @Override
    public void create(AccountRequest rq) {
        Account ac = accountMapper.toEntity(rq);
        ac.setId(null);
        ac.setGoogleid(null);
        if (accountRepository.existsBygmail(ac.getGmail())) {
            throw new BusinessException("Tài khoản đã tồn tại");
        }
        ac.setPassword(passwordEncoder.encode(rq.password()));
        ac.setEnabled(false);
        ac.setRole("USER");
        accountRepository.save(ac);
    }

    @Override
    @Transactional
    public void changeAccountStatus(Long id, Boolean enabled) {
        if (enabled == null) {
            throw new BusinessException("Trạng thái tài khoản không hợp lệ");
        }
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản"));

        if (!enabled && Boolean.TRUE.equals(account.getEnabled()) && isAdminRole(account.getRole())) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated()
                    && account.getGmail() != null
                    && account.getGmail().equalsIgnoreCase(authentication.getName())) {
                throw new BusinessException("Không thể tự vô hiệu hóa tài khoản quản trị đang đăng nhập");
            }

            long activeAdminCount = accountRepository
                    .findByEnabledTrueAndRoleContainingIgnoreCaseOrderByIdAsc("ADMIN")
                    .stream()
                    .filter(activeAdmin -> isAdminRole(activeAdmin.getRole()))
                    .count();
            if (activeAdminCount <= 1) {
                throw new BusinessException("Không thể vô hiệu hóa quản trị viên cuối cùng");
            }
        }

        account.setEnabled(enabled);
        accountRepository.save(account);
    }

    private boolean isAdminRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        return Arrays.stream(role.split(","))
                .map(String::trim)
                .anyMatch(value -> value.equalsIgnoreCase("ADMIN") || value.equalsIgnoreCase("ROLE_ADMIN"));
    }

    @Override
    public Page<AccountResponse> listAccount(Pageable page) {
        Page<Account> accountPage = accountRepository.findAll(page);
        return accountPage.map(accountMapper::toResponse);
    }

    @Override
    public List<AccountResponse> searchByEmail(String accountname, String email) {
        String nameQuery = accountname != null ? accountname.trim() : "";
        String emailQuery = email != null ? email.trim() : "";
        if (nameQuery.isEmpty() && emailQuery.isEmpty()) {
            return List.of();
        }
        String effectiveEmail = emailQuery.isEmpty() ? nameQuery : emailQuery;
        String effectiveName = nameQuery.isEmpty() ? emailQuery : nameQuery;
        List<Account> list = accountRepository
                .findByGmailContainingIgnoreCaseOrAccountnameContainingIgnoreCaseOrderByIdAsc(effectiveEmail, effectiveName);
        List<AccountResponse> listrq = new ArrayList<>(list.size());
        for (Account ac : list) {
            listrq.add(accountMapper.toResponse(ac));
        }
        return listrq;
    }

    @Override
    public void setGGPassword(String password, String newPassword) {
        Account current = SecurityUtils.requireCurrentAccount();
        Account account = accountRepository.findById(current.getId())
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
        if (account.getPassword() == null || account.getPassword().isEmpty()) {
            account.setPassword(passwordEncoder.encode(newPassword));
            accountRepository.save(account);
        } else {
            if (!passwordEncoder.matches(password, account.getPassword())) {
                throw new BusinessException("Mật khẩu hiện tại không chính xác");
            }
            account.setPassword(passwordEncoder.encode(newPassword));
            accountRepository.save(account);
        }
    }

    @Override
    public void seenGmail(String gmail) {
        String normalizedEmail = gmail != null ? gmail.trim().toLowerCase() : "";
        if (!rateLimiterService.allowRequest("otp:" + normalizedEmail, 1, Duration.ofSeconds(60))) {
            throw new BusinessException("Vui lòng đợi 60 giây trước khi yêu cầu gửi lại mã OTP");
        }
        emailVerificationService.sendOtp(gmail);
    }

    @Override
    public void checkCode(String gmail, String code) {
        if (emailVerificationService.verifyOtp(gmail, code)) {
            Account account = accountRepository.findBygmail(gmail)
                    .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
            account.setEnabled(true);
            accountRepository.save(account);
        } else {
            throw new BusinessException("Mã xác thực OTP không đúng hoặc đã hết hạn");
        }
    }

    @Override
    public void saveNewPasswrod(String gmail, String code, String newPasswrod) {
        if (emailVerificationService.verifyOtp(gmail, code)) {
            Account account = accountRepository.findBygmail(gmail)
                    .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
            account.setPassword(passwordEncoder.encode(newPasswrod));
            accountRepository.save(account);
        } else {
            throw new BusinessException("Mã xác thực OTP không đúng hoặc đã hết hạn");
        }
    }

    @Override
    public boolean hasPassword() {
        Account account = SecurityUtils.requireCurrentAccount();
        Account fullAccount = accountRepository.findById(account.getId())
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
        return fullAccount.getPassword() != null && !fullAccount.getPassword().isEmpty();
    }

    @Override
    public AuthSessionResult authenticateAndCreateSession(LoginRequest loginRequest) {
        String normEmail = loginRequest != null && loginRequest.gmail() != null
                ? loginRequest.gmail().trim().toLowerCase()
                : "";
        if (!normEmail.isEmpty() && !rateLimiterService.allowRequest("login:" + normEmail, 8, Duration.ofMinutes(5))) {
            throw new BusinessException("Quá nhiều lần thử đăng nhập liên tiếp. Vui lòng đợi 5 phút rồi thử lại.");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            normEmail,
                            loginRequest != null ? loginRequest.password() : ""
                    )
            );
        } catch (org.springframework.security.core.AuthenticationException ex) {
            throw new BadCredentialsException("Email hoặc mật khẩu không chính xác");
        }

        Account account = (Account) authentication.getPrincipal();
        if (account == null || !account.isEnabled()) {
            throw new BadCredentialsException("Email hoặc mật khẩu không chính xác");
        }

        String portal = loginRequest != null && loginRequest.portal() != null
                ? loginRequest.portal().trim().toUpperCase(java.util.Locale.ROOT)
                : "";
        boolean accountIsAdmin = isAdminRole(account.getRole());
        if (("CUSTOMER".equals(portal) && accountIsAdmin) || ("ADMIN".equals(portal) && !accountIsAdmin)) {
            log.warn("Rejected cross-portal login attempt: accountId={}, portal={}", account.getId(), portal);
            throw new BadCredentialsException("Email hoặc mật khẩu không chính xác");
        }

        RefreshToken refreshToken = refreshTokenService.createRefreshToken(account.getId());
        String accessToken = jwtService.generateToken(account);
        log.debug("Account login success: accountId={}", account.getId());
        return new AuthSessionResult(accountMapper.toResponse(account), refreshToken.getToken(), accessToken);
    }

    @Override
    public Map<String, String> refreshAccessToken(String refreshTokenStr) {
        if (refreshTokenStr == null || refreshTokenStr.isBlank()) {
            throw new BadCredentialsException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại");
        }
        RefreshToken refreshToken = refreshTokenService.finByToken(refreshTokenStr)
                .orElseThrow(() -> new BadCredentialsException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"));
        if (refreshToken.isRevoked()) {
            throw new BadCredentialsException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại");
        }
        RefreshToken verifiedToken = refreshTokenService.verifyExpiration(refreshToken);
        Account account = verifiedToken.getAccount();
        if (account == null || !account.isEnabled()) {
            if (account != null) {
                refreshTokenService.revokeAllAcoountToken(account.getId());
            }
            throw new BadCredentialsException("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại");
        }
        String newAccessToken = jwtService.generateToken(account);
        return Map.of("accessToken", newAccessToken);
    }

    @Override
    public void logoutSession(String refreshTokenStr) {
        if (refreshTokenStr != null && !refreshTokenStr.isBlank()) {
            refreshTokenService.finByToken(refreshTokenStr)
                    .ifPresent(refreshToken ->
                            refreshTokenService.revokeAllAcoountToken(refreshToken.getAccount().getId())
                    );
        }
    }

    @Override
    public AuthSessionResult verifyCodeAndCreateSession(String gmail, String code) {
        checkCode(gmail, code);
        Account account = accountRepository.findBygmail(gmail)
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(account.getId());
        String accessToken = jwtService.generateToken(account);
        log.debug("OTP verification success: accountId={}", account.getId());
        return new AuthSessionResult(accountMapper.toResponse(account), refreshToken.getToken(), accessToken);
    }

    @Override
    public AccountResponse resetForgotPassword(String gmail, String code, String newPassword) {
        saveNewPasswrod(gmail, code, newPassword);
        Account account = accountRepository.findBygmail(gmail)
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại"));
        return accountMapper.toResponse(account);
    }

    @Override
    public long countTotalAccounts() {
        return accountRepository.count();
    }
}
