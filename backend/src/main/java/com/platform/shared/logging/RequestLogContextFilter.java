package com.platform.shared.logging;

import com.platform.shared.security.ClientCountry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Coloca no MDC quem fez a requisição ({@code user} = e-mail do token) e de onde ({@code country}),
 * para que toda linha de log da requisição carregue esses dados. O Loki os recebe no fim da linha
 * ({@code | user=... country=...}) e o painel "Linha do tempo do usuário" do Grafana filtra por eles.
 *
 * Roda logo depois da cadeia do Spring Security, quando o usuário autenticado já é conhecido.
 */
@Component
@Order(SecurityProperties.DEFAULT_FILTER_ORDER + 1)
public class RequestLogContextFilter extends OncePerRequestFilter {

    public static final String MDC_USER = "user";
    public static final String MDC_COUNTRY = "country";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String country = ClientCountry.from(request);
        String user = currentUser();
        try {
            if (country != null) MDC.put(MDC_COUNTRY, country);
            if (user != null) MDC.put(MDC_USER, user);
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_COUNTRY);
            MDC.remove(MDC_USER);
        }
    }

    private static String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return null;
        return auth.getName();
    }
}
