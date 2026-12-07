package com.platform.shared.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    // base64 de "test-secret-key-for-testing-only-1234567890" (>= 256 bits para HS256)
    private static final String SECRET = "dGVzdC1zZWNyZXQta2V5LWZvci10ZXN0aW5nLW9ubHktMTIzNDU2Nzg5MA==";

    private final UserDetails userDetails =
        User.withUsername("a@b.com").password("x").authorities("ROLE_USER").build();

    private JwtService newService(String issuer, String audience) {
        JwtService jwt = new JwtService();
        ReflectionTestUtils.setField(jwt, "secretKey", SECRET);
        ReflectionTestUtils.setField(jwt, "issuer", issuer);
        ReflectionTestUtils.setField(jwt, "audience", audience);
        ReflectionTestUtils.setField(jwt, "accessTokenExpirationMs", 60_000L);
        ReflectionTestUtils.setField(jwt, "refreshTokenExpirationMs", 120_000L);
        return jwt;
    }

    private JwtService jwt;

    @BeforeEach
    void setUp() {
        jwt = newService("answer-platform", "answer-app");
    }

    @Test
    void generatesAndValidatesToken() {
        String token = jwt.generateAccessToken(userDetails);
        assertThat(jwt.extractUsername(token)).isEqualTo("a@b.com");
        assertThat(jwt.isTokenValid(token, userDetails)).isTrue();
    }

    @Test
    void includesRolesClaimWithoutRolePrefix() {
        UserDetails admin = User.withUsername("admin@b.com").password("x")
            .authorities("ROLE_ADMIN", "ROLE_STUDENT").build();
        String token = jwt.generateAccessToken(admin);

        @SuppressWarnings("unchecked")
        List<String> roles = jwt.extractClaim(token, c -> c.get("roles", List.class));
        assertThat(roles).containsExactlyInAnyOrder("ADMIN", "STUDENT");
    }

    @Test
    void rejectsTokenWithWrongAudience() {
        String foreignToken = newService("answer-platform", "outro-app").generateAccessToken(userDetails);
        assertThatThrownBy(() -> jwt.extractUsername(foreignToken))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsTokenWithWrongIssuer() {
        String foreignToken = newService("outro-emissor", "answer-app").generateAccessToken(userDetails);
        assertThatThrownBy(() -> jwt.extractUsername(foreignToken))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void accessAndRefreshTokens_carryDistinctTypeClaim() {
        String access = jwt.generateAccessToken(userDetails);
        String refresh = jwt.generateRefreshToken(userDetails);

        assertThat(jwt.extractTokenType(access)).isEqualTo(JwtService.TYPE_ACCESS);
        assertThat(jwt.extractTokenType(refresh)).isEqualTo(JwtService.TYPE_REFRESH);
        assertThat(jwt.isAccessToken(access)).isTrue();
        assertThat(jwt.isAccessToken(refresh)).isFalse();
    }

    @Test
    void extraClaimsCannotDowngradeAccessTokenType() {
        String token = jwt.generateAccessToken(
            new java.util.HashMap<>(java.util.Map.of(JwtService.CLAIM_TYPE, JwtService.TYPE_REFRESH)), userDetails);
        assertThat(jwt.isAccessToken(token)).isTrue();
    }
}
