package com.example.MyProject.AUTH.controller;

import com.example.MyProject.AUTH.dto.auth.request.AccountRequest;
import com.example.MyProject.AUTH.dto.auth.request.ChangePasswordRequest;
import com.example.MyProject.AUTH.dto.auth.request.ForgotPasswordRequest;
import com.example.MyProject.AUTH.dto.auth.request.LoginRequest;
import com.example.MyProject.AUTH.dto.auth.request.SendOtpRequest;
import com.example.MyProject.AUTH.dto.auth.request.VerifyOtpRequest;
import com.example.MyProject.AUTH.dto.auth.response.AccountResponse;
import com.example.MyProject.AUTH.service.AccountService;
import com.example.MyProject.AUTH.service.AccountService.AuthSessionResult;
import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import com.example.MyProject.common.ProcessPageable;
import com.example.MyProject.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/account")
public class AccountController extends BaseController {

    private static final long REFRESH_COOKIE_MAX_AGE = 7L * 24 * 60 * 60;
    private static final Set<String> DEFAULT_COOKIE_ORIGINS = Set.of(
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:5500",
            "http://127.0.0.1:5500",
            "http://localhost:8080",
            "http://127.0.0.1:8080",
            "https://hoang89computer.vercel.app",
            "https://vankhuongdev.id.vn",
            "https://www.vankhuongdev.id.vn"
    );

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173,http://localhost:5500,http://127.0.0.1:5500,http://localhost:8080,http://127.0.0.1:8080,https://hoang89computer.vercel.app,https://vankhuongdev.id.vn,https://www.vankhuongdev.id.vn}")
    private String allowedOriginsRaw;

    private final AccountService accountService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<Page<AccountResponse>> showAccount(
            @RequestParam(name = "page_no", defaultValue = "0") int page,
            @RequestParam(name = "page_size", defaultValue = "10") int size,
            @RequestParam(name = "sortBy", defaultValue = "id") String sortBy,
            @RequestParam(name = "sortDir", defaultValue = "asc") String sortDir
    ) {
        Pageable pageable = ProcessPageable.createPageable(page, size, sortBy, sortDir);
        return ApiResponse.successData(accountService.listAccount(pageable));
    }

    @PutMapping("/{id}/enable")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<String> updateAccount(@PathVariable("id") Long id, @RequestBody Boolean enabled) {
        accountService.changeAccountStatus(id, enabled);
        return createSuccessResponse("update enable success");
    }

    @GetMapping("/gmail")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<List<AccountResponse>> searchAccount(
            @RequestParam(name = "accountname", required = false) String accountname,
            @RequestParam(name = "gmail", required = false) String gmail
    ) {
        return createSuccessWithMessage(
                "Đã tìm thấy Account!",
                accountService.searchByEmail(accountname, gmail)
        );
    }

    @PostMapping("/register")
    public ApiResponse<String> createAccount(@Valid @RequestBody AccountRequest accountRequest) {
        accountService.create(accountRequest);
        return createSuccessResponse("Create Account successs");
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Map<String, Object>>> login(
            @RequestBody LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        AuthSessionResult session = accountService.authenticateAndCreateSession(loginRequest);
        ResponseCookie cookie = buildRefreshCookie(session.refreshToken(), REFRESH_COOKIE_MAX_AGE, request);
        response.addHeader("Set-Cookie", cookie.toString());
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("id", session.account().id());
        payload.put("accountname", session.account().accountname());
        payload.put("gmail", session.account().gmail());
        payload.put("role", session.account().role());
        payload.put("enabled", session.account().enabled());
        if (session.accessToken() != null && !session.accessToken().isBlank()) {
            payload.put("accessToken", session.accessToken());
        }
        return ResponseEntity.ok(ApiResponse.successData("Đăng nhập thành công", payload));
    }

    @PostMapping("/refresh-token")
    public ApiResponse<Map<String, String>> refreshToken(
            @CookieValue(value = "refreshToken", required = false) String refreshTokenStr,
            HttpServletRequest request
    ) {
        verifyCookieOrigin(request);
        return ApiResponse.successData(accountService.refreshAccessToken(refreshTokenStr));
    }

    @PostMapping("/logout")
    public ApiResponse<ResponseEntity<?>> logout(
            @CookieValue(value = "refreshToken", required = false) String refreshTokenStr,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        verifyCookieOrigin(request);
        if (request.getSession(false) != null) {
            request.getSession().invalidate();
        }
        accountService.logoutSession(refreshTokenStr);
        ResponseCookie deleteCookie = buildRefreshCookie("", 0, request);
        response.addHeader("Set-Cookie", deleteCookie.toString());
        return ApiResponse.successData(new ResponseEntity<>(Map.of("message", "Logout Successfully"), HttpStatus.OK));
    }

    @PostMapping("/set-gg-password")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<String> setGGPassword(
            @RequestBody(required = false) ChangePasswordRequest body,
            @RequestParam(required = false) String password,
            @RequestParam(required = false) String newPassword
    ) {
        String resolvedOld = body != null && body.password() != null ? body.password() : (password != null ? password : "");
        String resolvedNew = body != null && body.newPassword() != null ? body.newPassword() : newPassword;
        if (resolvedNew == null || resolvedNew.length() < 6) {
            throw new BusinessException("Mật khẩu mới phải có tối thiểu 6 ký tự");
        }
        accountService.setGGPassword(resolvedOld, resolvedNew);
        return createSuccessResponse("Đổi mật khẩu thành công");
    }

    @PostMapping("/send-code")
    public ApiResponse<String> sendCode(
            @RequestBody(required = false) SendOtpRequest body,
            @RequestParam(required = false) String gmail
    ) {
        String resolvedGmail = body != null && body.gmail() != null ? body.gmail() : gmail;
        if (resolvedGmail == null || resolvedGmail.isBlank()) {
            throw new BusinessException("Vui lòng nhập địa chỉ email");
        }
        accountService.seenGmail(resolvedGmail);
        return createSuccessResponse("Đã gửi mã OTP");
    }

    @PostMapping("/check-code")
    public ApiResponse<AccountResponse> checkCode(
            @RequestBody(required = false) VerifyOtpRequest body,
            @RequestParam(required = false) String gmail,
            @RequestParam(required = false) String code,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String resolvedGmail = body != null && body.gmail() != null ? body.gmail() : gmail;
        String resolvedCode = body != null && body.code() != null ? body.code() : code;
        AuthSessionResult session = accountService.verifyCodeAndCreateSession(resolvedGmail, resolvedCode);
        ResponseCookie cookie = buildRefreshCookie(session.refreshToken(), REFRESH_COOKIE_MAX_AGE, request);
        response.addHeader("Set-Cookie", cookie.toString());
        return createSuccessWithMessage("Xác thực mã thành công", session.account());
    }

    @PutMapping("/forgot-password")
    public ApiResponse<AccountResponse> forgotPassword(
            @RequestBody(required = false) ForgotPasswordRequest body,
            @RequestParam(required = false) String gmail,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String newPassword
    ) {
        String resolvedGmail = body != null && body.gmail() != null ? body.gmail() : gmail;
        String resolvedCode = body != null && body.code() != null ? body.code() : code;
        String resolvedNewPass = body != null && body.newPassword() != null ? body.newPassword() : newPassword;
        if (resolvedNewPass == null || resolvedNewPass.length() < 6) {
            throw new BusinessException("Mật khẩu mới phải có tối thiểu 6 ký tự");
        }
        AccountResponse account = accountService.resetForgotPassword(resolvedGmail, resolvedCode, resolvedNewPass);
        return createSuccessWithMessage("Đổi mật khẩu thành công", account);
    }

    @GetMapping("/check-password")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<Map<String, Boolean>> checkPasswordExists() {
        boolean hasPassword = accountService.hasPassword();
        return createSuccessWithMessage("Check password success!", Map.of("hasPassword", hasPassword));
    }

    private Set<String> resolveAllowedCookieOrigins() {
        if (allowedOriginsRaw == null || allowedOriginsRaw.isBlank()) {
            return DEFAULT_COOKIE_ORIGINS;
        }
        Set<String> origins = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(HashSet::new));
        origins.add("http://localhost:8080");
        origins.add("http://127.0.0.1:8080");
        return origins;
    }

    private void verifyCookieOrigin(HttpServletRequest request) {
        if (request == null) return;
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank() && !resolveAllowedCookieOrigins().contains(origin.trim())) {
            throw new SecurityException("Origin không được phép thực hiện thao tác phiên đăng nhập");
        }
    }

    private ResponseCookie buildRefreshCookie(String token, long maxAgeSeconds, HttpServletRequest request) {
        boolean isHttps = request != null && (
                request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"))
        );
        return ResponseCookie.from("refreshToken", token)
                .httpOnly(true)
                .secure(isHttps)
                .path("/")
                .maxAge(maxAgeSeconds)
                .sameSite(isHttps ? "None" : "Lax")
                .build();
    }
}
