package com.platform.modules.webpush;

import com.platform.config.WebPushConfig;
import com.platform.modules.webpush.entity.WebPushSubscription;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Transporte do Web Push: encripta o payload para a assinatura (RFC 8291), assina o VAPID
 * (RFC 8292) e faz o POST no push service. Não conhece regras de negócio (dedup, preferências) —
 * isso é do {@link WebPushService}.
 *
 * Sem chaves VAPID (ou chaves inválidas) fica desativado: {@link #isEnabled()} = false e nada é enviado.
 */
@Slf4j
@Component
public class WebPushClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** Validade do JWT VAPID (a RFC limita a 24h). */
    private static final Duration JWT_TTL = Duration.ofHours(12);

    private final WebPushConfig config;
    private final ECPrivateKey vapidPrivateKey;
    private final HttpClient http;

    public WebPushClient(WebPushConfig config) {
        this.config = config;
        this.vapidPrivateKey = loadPrivateKey(config);
        this.http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    public boolean isEnabled() {
        return vapidPrivateKey != null;
    }

    /** Chave pública VAPID (base64url) ou vazio quando desativado. */
    public String publicKey() {
        return isEnabled() ? config.getPublicKey().trim() : "";
    }

    /** Valida o endpoint contra a lista de push services aceitos (anti-SSRF): https + host conhecido. */
    public boolean isAllowedEndpoint(String endpoint) {
        try {
            URI uri = URI.create(endpoint.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) return false;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return config.getAllowedHosts().stream()
                .map(h -> h.trim().toLowerCase(Locale.ROOT))
                .anyMatch(h -> !h.isEmpty() && (host.equals(h) || host.endsWith("." + h)));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Envia um payload (JSON em UTF-8) para uma assinatura.
     *
     * @return status HTTP do push service (201 = aceito; 404/410 = assinatura expirada)
     */
    public int deliver(WebPushSubscription subscription, byte[] payload)
            throws IOException, InterruptedException, GeneralSecurityException {
        if (!isEnabled()) {
            throw new IllegalStateException("Web Push desativado (sem chaves VAPID)");
        }
        byte[] body = WebPushCrypto.encrypt(
            payload,
            WebPushCrypto.b64urlDecode(subscription.getP256dh()),
            WebPushCrypto.b64urlDecode(subscription.getAuth()));

        String endpoint = subscription.getEndpoint();
        long exp = Instant.now().plus(JWT_TTL).getEpochSecond();
        String jwt = WebPushCrypto.vapidJwt(WebPushCrypto.audienceOf(endpoint), config.getSubject(), exp, vapidPrivateKey);

        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
            .timeout(TIMEOUT)
            .header("Content-Type", "application/octet-stream")
            .header("Content-Encoding", "aes128gcm")
            .header("TTL", String.valueOf(config.getTtlSeconds()))
            .header("Urgency", "normal")
            .header("Authorization", "vapid t=" + jwt + ", k=" + publicKey())
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
            .build();

        HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
        return response.statusCode();
    }

    private static ECPrivateKey loadPrivateKey(WebPushConfig config) {
        if (!config.isEnabled()) {
            log.info("event=web_push_disabled reason=missing_vapid_keys");
            return null;
        }
        try {
            // Valida também a pública: precisa ser um ponto P-256 válido para o navegador aceitar.
            WebPushCrypto.decodePublicKey(WebPushCrypto.b64urlDecode(config.getPublicKey()));
            ECPrivateKey key = WebPushCrypto.decodePrivateKey(WebPushCrypto.b64urlDecode(config.getPrivateKey()));
            log.info("event=web_push_enabled");
            return key;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Nunca loga a chave — só o motivo.
            log.warn("event=web_push_disabled reason=invalid_vapid_keys detail={}", e.getMessage());
            return null;
        }
    }
}
