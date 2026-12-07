package com.platform.shared.security;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter();
        filter.setTrustedProxies(List.of());
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse fire(String method, String uri, String remoteAddr,
                                         String xForwardedFor, String cfConnectingIp)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        request.setRemoteAddr(remoteAddr);
        if (xForwardedFor != null) request.addHeader("X-Forwarded-For", xForwardedFor);
        if (cfConnectingIp != null) request.addHeader("CF-Connecting-IP", cfConnectingIp);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void login_exceedingLimitOf5PerMinute_returns429WithJsonBody() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse ok = fire("POST", "/api/auth/login", "10.0.0.1", null, null);
            assertThat(ok.getStatus()).isNotEqualTo(429);
        }

        MockHttpServletResponse blocked = fire("POST", "/api/auth/login", "10.0.0.1", null, null);

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentAsString()).contains("TOO_MANY_REQUESTS");
    }

    @Test
    void unmatchedRoute_isNeverRateLimited() throws Exception {
        for (int i = 0; i < 50; i++) {
            MockHttpServletResponse response = fire("GET", "/api/plans", "10.0.0.1", null, null);
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void forwardedForHeader_fromUntrustedSource_isIgnored() throws Exception {
        // register tem limite 3/min; cada request forja um XFF diferente, mas o IP real é o mesmo
        for (int i = 0; i < 3; i++) {
            MockHttpServletResponse ok = fire("POST", "/api/auth/register", "10.0.0.1", "1.2.3." + i, null);
            assertThat(ok.getStatus()).isNotEqualTo(429);
        }

        MockHttpServletResponse blocked = fire("POST", "/api/auth/register", "10.0.0.1", "9.9.9.9", null);

        assertThat(blocked.getStatus()).isEqualTo(429); // XFF forjado não cria buckets separados
    }

    @Test
    void cfConnectingIp_fromTrustedProxy_isHonoredPerClient() throws Exception {
        filter.setTrustedProxies(List.of("10.0.0.1"));

        // 3 requests do cliente A esgotam o limite de register só para A
        for (int i = 0; i < 3; i++) {
            fire("POST", "/api/auth/register", "10.0.0.1", null, "200.1.1.1");
        }
        MockHttpServletResponse clientABlocked = fire("POST", "/api/auth/register", "10.0.0.1", null, "200.1.1.1");
        MockHttpServletResponse clientBAllowed = fire("POST", "/api/auth/register", "10.0.0.1", null, "200.2.2.2");

        assertThat(clientABlocked.getStatus()).isEqualTo(429);
        assertThat(clientBAllowed.getStatus()).isNotEqualTo(429);
    }

    @Test
    void authenticatedUser_isLimitedByUsernameNotByIp() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
            new TestingAuthenticationToken("ana@x.com", "pw", "ROLE_STUDENT"));

        // checkout tem limite 5/min; alterna IPs para provar que a chave é o usuário
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse ok = fire("POST", "/api/billing/checkout", "10.0.0." + i, null, null);
            assertThat(ok.getStatus()).isNotEqualTo(429);
        }

        MockHttpServletResponse blocked = fire("POST", "/api/billing/checkout", "10.0.0.99", null, null);

        assertThat(blocked.getStatus()).isEqualTo(429);
    }

    @Test
    void cidrTrustedProxy_honorsCfConnectingIp_evenWhenContainerIpChanges() throws Exception {
        // Faixa da rede Docker: o cloudflared pode vir de qualquer IP dela após recriação.
        filter.setTrustedProxies(List.of("172.16.0.0/12"));

        for (int i = 0; i < 5; i++) {
            fire("POST", "/api/auth/login", "172.18.0." + (i + 2), null, "200.1.1.1");
        }
        MockHttpServletResponse clientABlocked = fire("POST", "/api/auth/login", "172.20.0.5", null, "200.1.1.1");
        MockHttpServletResponse clientBAllowed = fire("POST", "/api/auth/login", "172.18.0.2", null, "200.2.2.2");

        assertThat(clientABlocked.getStatus()).isEqualTo(429);
        assertThat(clientBAllowed.getStatus()).isNotEqualTo(429);
    }

    @Test
    void cfConnectingIp_fromOutsideCidr_isIgnored() throws Exception {
        filter.setTrustedProxies(List.of("172.16.0.0/12"));

        // 8.8.8.8 não é proxy confiável: o header forjado não separa buckets
        for (int i = 0; i < 5; i++) {
            fire("POST", "/api/auth/login", "8.8.8.8", null, "200.1.1." + i);
        }
        MockHttpServletResponse blocked = fire("POST", "/api/auth/login", "8.8.8.8", null, "200.9.9.9");

        assertThat(blocked.getStatus()).isEqualTo(429);
    }

    @Test
    void bucketIsKeyedByRulePattern_soVaryingThePathDoesNotBypassTheLimit() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
            new TestingAuthenticationToken("ana@x.com", "pw", "ROLE_STUDENT"));

        // report tem limite 10/min; cada request usa um id diferente no path
        for (int i = 0; i < 10; i++) {
            MockHttpServletResponse ok = fire("POST", "/api/questions/q" + i + "/report", "10.0.0.1", null, null);
            assertThat(ok.getStatus()).isNotEqualTo(429);
        }
        MockHttpServletResponse blocked = fire("POST", "/api/questions/outra/report", "10.0.0.1", null, null);

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(filter.bucketCount()).isEqualTo(1);
    }
}
