package com.example.MyProject.common;

import com.example.MyProject.AUTH.entity.Account;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * Centralized helper to extract the authenticated {@link Account} resolved from a verified JWT Access Token.
 * Never trusts client-supplied account IDs and safely rejects non-JWT principals (anonymous / transient OAuth2 session).
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Account requireCurrentAccount() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Account account) || account.getId() == null) {
            throw new InsufficientAuthenticationException("Vui lòng đăng nhập bằng Access Token hợp lệ");
        }
        return account;
    }

    public static boolean isCurrentAdmin() {
        return findCurrentAccount()
                .map(Account::getRole)
                .filter(role -> role != null && !role.isBlank())
                .map(role -> java.util.Arrays.stream(role.split(","))
                        .map(String::trim)
                        .anyMatch(r -> "ADMIN".equalsIgnoreCase(r) || "ROLE_ADMIN".equalsIgnoreCase(r)))
                .orElse(false);
    }

    public static Optional<Account> findCurrentAccount() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Account account && account.getId() != null) {
            return Optional.of(account);
        }
        return Optional.empty();
    }
}
