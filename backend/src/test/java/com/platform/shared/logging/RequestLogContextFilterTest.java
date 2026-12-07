package com.platform.shared.logging;

import com.platform.shared.security.ClientCountry;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RequestLogContextFilterTest {

    private final RequestLogContextFilter filter = new RequestLogContextFilter();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void putsUserAndCountryDuringTheRequestAndCleansUpAfter() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            "ana@x.com", null, AuthorityUtils.createAuthorityList("ROLE_STUDENT")));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/users/me");
        req.addHeader(ClientCountry.HEADER, "PT");
        Map<String, String> seen = new HashMap<>();
        FilterChain chain = (rq, rs) -> {
            seen.put("user", MDC.get(RequestLogContextFilter.MDC_USER));
            seen.put("country", MDC.get(RequestLogContextFilter.MDC_COUNTRY));
        };

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(seen).containsEntry("user", "ana@x.com").containsEntry("country", "PT");
        assertThat(MDC.get(RequestLogContextFilter.MDC_USER)).isNull();
        assertThat(MDC.get(RequestLogContextFilter.MDC_COUNTRY)).isNull();
    }

    @Test
    void anonymousRequestWithoutHeaderLeavesMdcEmpty() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
            "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        Map<String, String> seen = new HashMap<>();
        FilterChain chain = (rq, rs) -> {
            seen.put("user", MDC.get(RequestLogContextFilter.MDC_USER));
            seen.put("country", MDC.get(RequestLogContextFilter.MDC_COUNTRY));
        };

        filter.doFilter(new MockHttpServletRequest("GET", "/api/plans"), new MockHttpServletResponse(), chain);

        assertThat(seen.get("user")).isNull();
        assertThat(seen.get("country")).isNull();
    }
}
