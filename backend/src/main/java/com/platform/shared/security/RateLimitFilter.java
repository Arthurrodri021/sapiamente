package com.platform.shared.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    /** Bucket + último acesso (para descartar buckets ociosos — ver {@link #evictIdle}). */
    private static final class Entry {
        final Bucket bucket;
        volatile long lastAccessMs;
        Entry(Bucket bucket, long now) { this.bucket = bucket; this.lastAccessMs = now; }
    }

    /** Um bucket ocioso por mais que isso já estaria cheio de novo (refill de 1 min) — pode sair. */
    private static final long IDLE_EVICT_MS = Duration.ofMinutes(5).toMillis();
    /** A varredura só roda quando o mapa passa deste tamanho (custo zero no caso comum). */
    private static final int SWEEP_THRESHOLD = 10_000;

    private final Map<String, Entry> buckets = new ConcurrentHashMap<>();
    private final AntPathMatcher matcher = new AntPathMatcher();
    private final AtomicBoolean sweeping = new AtomicBoolean(false);

    /**
     * Proxies confiáveis (IP exato ou CIDR — ex.: a sub-rede Docker do {@code cloudflared}). Só
     * quando a conexão vem de um deles é que CF-Connecting-IP / X-Forwarded-For são considerados —
     * caso contrário seriam facilmente forjáveis. Vazio => usa sempre o IP da conexão direta, o que
     * atrás do túnel colapsa todos os visitantes num único IP (rate limit global).
     */
    private volatile TrustedProxyMatcher trustedProxies = TrustedProxyMatcher.none();

    @Value("${platform.security.trusted-proxies:}")
    public void setTrustedProxies(List<String> entries) {
        this.trustedProxies = TrustedProxyMatcher.of(entries);
        if (trustedProxies.isEmpty()) {
            log.warn("event=rate_limit_no_trusted_proxies "
                + "message=TRUSTED_PROXIES vazio: atras de proxy/tunel o rate limit vira global");
        }
    }

    /** Limite por minuto: (método, padrão Ant, capacidade). */
    private record Rule(String method, String pattern, int limit) {}

    private static final List<Rule> RULES = List.of(
        // Autenticação
        new Rule("POST", "/api/auth/login",               5),
        new Rule("POST", "/api/auth/register",            3),
        new Rule("POST", "/api/auth/forgot-password",     3),
        new Rule("POST", "/api/auth/resend-confirmation", 3),
        new Rule("POST", "/api/auth/reset-password",      10),
        new Rule("POST", "/api/auth/refresh",             30),
        new Rule("GET",  "/api/auth/confirm-email",       5),
        new Rule("POST", "/api/auth/google",              10),
        new Rule("POST", "/api/auth/app-handoff/redeem",  10),
        new Rule("POST", "/api/users/me/app-handoff",     10),
        new Rule("POST", "/api/contact",                  5),
        // Eventos de uso: o cliente envia em lote a cada ~15 s; isto barra rajadas/abuso.
        new Rule("POST", "/api/events",                   30),
        // Conta autenticada: troca de senha e de e-mail (evita brute force / abuso de envio de e-mail)
        new Rule("PATCH", "/api/users/me/password",              5),
        new Rule("POST",  "/api/users/me/email-change-request",  5),
        new Rule("POST",  "/api/users/me/email-change-confirm",  10),
        new Rule("POST",  "/api/users/me/avatar",               10),
        // Web Push: o backend faz POST no endpoint do navegador — barra rajadas de (des)assinatura/teste
        new Rule("POST",   "/api/push/subscriptions",           10),
        new Rule("DELETE", "/api/push/subscriptions",           10),
        new Rule("POST",   "/api/push/dev/**",                  10),
        // Negócio (chave por usuário quando autenticado)
        new Rule("POST", "/api/exams/*/attempts",         30),
        new Rule("POST", "/api/attempts/*/answers",       120),
        new Rule("POST", "/api/roleta/sessions",          30),
        new Rule("POST", "/api/roleta/sessions/**",       120),
        // Lote de questões da trilha (limitado em tamanho pelo backend; rate limit dificulta
        // reconstruir o banco de questões via chamadas repetidas).
        new Rule("GET",  "/api/roleta/trilhas/*/questoes", 20),
        // Roleta guest (visitante não autenticado — chave por IP)
        new Rule("GET",  "/api/public/roleta/questions",  30),
        new Rule("POST", "/api/public/roleta/answer",     120),
        // Blog público (visitante — chave por IP; um bucket para todo o blog, 60 leituras/min por visitante)
        new Rule("GET",  "/api/public/blog/**",           60),
        // Pagamentos
        new Rule("POST", "/api/billing/checkout",         5),
        new Rule("POST", "/api/billing/coins/checkout",   5),
        new Rule("POST", "/api/billing/coupons/*/redeem",  10),
        // Conferência de compra do Google Play (o app também chama ao restaurar compras)
        new Rule("POST", "/api/billing/google/verify",    20),
        // Recompensa do intersticial premiado da Trilha (já tem limite diário; isto barra rajadas)
        new Rule("POST", "/api/ads/reward/trilha",         6),
        new Rule("POST", "/api/ads/reward/hearts",         6),
        // Denúncia de questão (evita spam de reports por usuário)
        new Rule("POST", "/api/questions/*/report",       10),
        // Upload de provas/imagens no admin (operação pesada; ADMIN-only, limite generoso)
        new Rule("POST", "/api/admin/provas",             20),
        new Rule("POST", "/api/admin/provas/*/images",    20),
        new Rule("POST", "/api/admin/blog/cover",         20)
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();

        Rule rule = ruleFor(method, path);
        if (rule == null) {
            chain.doFilter(request, response);
            return;
        }

        // Chave pelo PADRÃO da regra (não pelo path real): variar o path (ex.: um UUID aleatório em
        // /api/questions/*/report) não cria buckets novos, e a cardinalidade fica clientes × regras.
        String client = resolveClientKey(request);
        String key = client + ":" + rule.method() + ":" + rule.pattern();
        long now = System.currentTimeMillis();
        Entry entry = buckets.computeIfAbsent(key, k -> new Entry(buildBucket(rule.limit()), now));
        entry.lastAccessMs = now;
        if (buckets.size() > SWEEP_THRESHOLD) {
            evictIdle(now);
        }

        if (entry.bucket.tryConsume(1)) {
            chain.doFilter(request, response);
        } else {
            log.warn("event=rate_limit_exceeded client={} path={}", client, path);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("""
                {"error":"TOO_MANY_REQUESTS","message":"Muitas tentativas. Aguarde alguns instantes e tente novamente."}
                """);
        }
    }

    private Rule ruleFor(String method, String path) {
        for (Rule rule : RULES) {
            if (rule.method().equalsIgnoreCase(method) && matcher.match(rule.pattern(), path)) {
                return rule;
            }
        }
        return null;
    }

    /** Remove buckets ociosos. Uma varredura por vez; as demais requisições seguem sem esperar. */
    private void evictIdle(long now) {
        if (!sweeping.compareAndSet(false, true)) return;
        try {
            buckets.entrySet().removeIf(e -> now - e.getValue().lastAccessMs > IDLE_EVICT_MS);
        } finally {
            sweeping.set(false);
        }
    }

    /** Visível para teste. */
    int bucketCount() {
        return buckets.size();
    }

    private Bucket buildBucket(int capacity) {
        return Bucket.builder()
            .addLimit(Bandwidth.builder()
                .capacity(capacity)
                .refillIntervally(capacity, Duration.ofMinutes(1))
                .build())
            .build();
    }

    /** Usa o usuário autenticado como chave quando disponível; caso contrário, o IP. */
    private String resolveClientKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return "user:" + auth.getName();
        }
        return "ip:" + resolveIp(request);
    }

    private String resolveIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        // Só confia em headers de encaminhamento se a conexão vier de um proxy confiável.
        if (trustedProxies.matches(remoteAddr)) {
            String cfIp = request.getHeader("CF-Connecting-IP");
            if (cfIp != null && !cfIp.isBlank()) {
                return cfIp.trim();
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remoteAddr;
    }
}
