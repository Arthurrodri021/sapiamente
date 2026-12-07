package com.platform.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * IP do cliente para fins de AUDITORIA (best-effort): lê CF-Connecting-IP / X-Forwarded-For
 * (primeiro salto) / RemoteAddr da requisição corrente. Devolve "unknown" fora de um contexto web.
 *
 * NÃO é um controle de segurança — o rate limiting usa a resolução estrita por trusted-proxies do
 * {@link RateLimitFilter}. Aqui o objetivo é apenas registrar o IP nos eventos de auditoria.
 */
public final class ClientIp {

    private ClientIp() {}

    public static String fromCurrentRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra)) {
            return "unknown";
        }
        HttpServletRequest req = sra.getRequest();
        String cf = req.getHeader("CF-Connecting-IP");
        if (cf != null && !cf.isBlank()) {
            return cf.trim();
        }
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
