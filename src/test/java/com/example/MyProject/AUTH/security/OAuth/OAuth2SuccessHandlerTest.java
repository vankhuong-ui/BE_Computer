package com.example.MyProject.AUTH.security.OAuth;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.RefreshToken;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.security.jwt.JwtService;
import com.example.MyProject.AUTH.security.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class OAuth2SuccessHandlerTest {

    private AccountRepository accountRepository;
    private RefreshTokenService refreshTokenService;
    private JwtService jwtService;
    private OAuth2SuccessHandler handler;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        jwtService = mock(JwtService.class);
        handler = new OAuth2SuccessHandler(accountRepository, refreshTokenService, jwtService);
        ReflectionTestUtils.setField(handler, "frontendUrl", "https://vankhuongdev.id.vn");
    }

    @Test
    void blocksAdminAccountGoogleLoginWithoutLinkingOrIssuingTokens() throws Exception {
        Account admin = new Account();
        admin.setId(1L);
        admin.setGmail("admin@hkcomputer.vn");
        admin.setAccountname("Admin HK");
        admin.setRole("ADMIN");
        admin.setEnabled(true);

        OAuth2User oauth2User = mock(OAuth2User.class);
        when(oauth2User.getAttribute("sub")).thenReturn("google-sub-admin");
        when(oauth2User.getAttribute("email")).thenReturn("admin@hkcomputer.vn");
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(oauth2User);

        when(accountRepository.findByGoogleid("google-sub-admin")).thenReturn(Optional.empty());
        when(accountRepository.findBygmail("admin@hkcomputer.vn")).thenReturn(Optional.of(admin));

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).isEqualTo("https://vankhuongdev.id.vn/?error=oauth_portal_denied");
        assertThat(response.getHeader("Set-Cookie")).isNull();
        assertThat(session.isInvalid()).isTrue();
        verify(accountRepository, never()).save(any());
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void allowsCustomerAccountGoogleLoginAndRedirectsToStoreHome() throws Exception {
        Account customer = new Account();
        customer.setId(22L);
        customer.setGmail("khach@gmail.com");
        customer.setAccountname("Khach Hang");
        customer.setRole("USER");
        customer.setEnabled(true);

        OAuth2User oauth2User = mock(OAuth2User.class);
        when(oauth2User.getAttribute("sub")).thenReturn("google-sub-user");
        when(oauth2User.getAttribute("email")).thenReturn("khach@gmail.com");
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(oauth2User);

        when(accountRepository.findByGoogleid("google-sub-user")).thenReturn(Optional.of(customer));
        when(jwtService.generateToken(customer)).thenReturn("jwt-token-user");
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken("refresh-token-user");
        when(refreshTokenService.createRefreshToken(22L)).thenReturn(refreshToken);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl())
                .startsWith("https://vankhuongdev.id.vn/#accessToken=jwt-token-user")
                .contains("&role=USER");
        assertThat(response.getHeader("Set-Cookie")).contains("refreshToken=refresh-token-user");
    }
}
