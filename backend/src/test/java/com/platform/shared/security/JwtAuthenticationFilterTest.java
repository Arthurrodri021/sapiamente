package com.platform.shared.security;

import com.platform.modules.platformaccess.PlatformAccessService;
import com.platform.modules.rewards.ActivityDayService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQta2V5LWZvci10ZXN0aW5nLW9ubHktMTIzNDU2Nzg5MA==";

    private final UserDetails ana =
        User.withUsername("ana@x.com").password("x").authorities("ROLE_STUDENT").build();

    private JwtService jwt;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        jwt = new JwtService();
        ReflectionTestUtils.setField(jwt, "secretKey", SECRET);
        ReflectionTestUtils.setField(jwt, "issuer", "answer-platform");
        ReflectionTestUtils.setField(jwt, "audience", "answer-app");
        ReflectionTestUtils.setField(jwt, "accessTokenExpirationMs", 60_000L);
        ReflectionTestUtils.setField(jwt, "refreshTokenExpirationMs", 120_000L);

        UserDetailsService uds = mock(UserDetailsService.class);
        when(uds.loadUserByUsername("ana@x.com")).thenReturn(ana);
        filter = new JwtAuthenticationFilter(jwt, uds,
            mock(PlatformAccessService.class), mock(ActivityDayService.class));
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private boolean authenticates(String bearer) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/dashboard/me");
        req.addHeader("Authorization", "Bearer " + bearer);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
        boolean ok = SecurityContextHolder.getContext().getAuthentication() != null;
        SecurityContextHolder.clearContext();
        return ok;
    }

    @Test
    void accessToken_authenticates() throws Exception {
        assertThat(authenticates(jwt.generateAccessToken(ana))).isTrue();
    }

    @Test
    void refreshToken_isNotAcceptedAsAccessToken() throws Exception {
        // Antes: o refresh (24 h) autenticava como Bearer e sobrevivia a logout/reset de senha.
        assertThat(authenticates(jwt.generateRefreshToken(ana))).isFalse();
    }

    @Test
    void garbageToken_doesNotAuthenticate() throws Exception {
        assertThat(authenticates("nao.e.jwt")).isFalse();
    }
}
