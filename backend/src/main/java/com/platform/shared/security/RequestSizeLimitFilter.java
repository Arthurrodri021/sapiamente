package com.platform.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Rejeita (413) requisições NÃO-multipart cujo corpo excede o limite, evitando exaustão de memória
 * por JSON gigante (Tomcat não impõe teto ao corpo JSON por padrão). Uploads multipart têm teto
 * próprio (spring.servlet.multipart.*) e são ignorados aqui.
 *
 * Limitação: só checa quando há Content-Length. Corpos chunked (sem Content-Length) passam — clientes
 * de API normais enviam Content-Length; a borda (Cloudflare) impõe teto adicional em produção.
 */
@Slf4j
@Component
@Order(0)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    /** Teto do corpo não-multipart. Default 2 MB — folgado para os JSONs da API (respostas, questões). */
    @Value("${platform.security.max-json-body-bytes:2097152}")
    private long maxJsonBodyBytes;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String contentType = request.getContentType();
        boolean multipart = contentType != null
            && contentType.toLowerCase().startsWith("multipart/");
        long length = request.getContentLengthLong();

        if (!multipart && length > maxJsonBodyBytes) {
            log.warn("event=request_too_large path={} bytes={} limit={}",
                request.getRequestURI(), length, maxJsonBodyBytes);
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"Corpo da requisição excede o limite permitido.\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
