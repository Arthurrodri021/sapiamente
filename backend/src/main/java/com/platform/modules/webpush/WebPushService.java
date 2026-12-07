package com.platform.modules.webpush;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.modules.webpush.dto.WebPushPublicKeyResponse;
import com.platform.modules.webpush.dto.WebPushSubscriptionRequest;
import com.platform.modules.webpush.entity.NotificationLog;
import com.platform.modules.webpush.entity.WebPushSubscription;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Notificações push no navegador (Web Push W3C + VAPID).
 *
 * <h2>Uso por outros módulos</h2>
 * O ponto de entrada é {@link #send(UUID, String, String, String, String, String)}. Ele é
 * <b>genérico</b>: não olha preferências do usuário — quem chama decide se o usuário quer aquele
 * tipo de notificação (ex.: {@code UserPreferences.notifyExams} para o lembrete de provas).
 * <pre>{@code
 * if (prefs.isNotifyExams()) {
 *     webPushService.send(userId, "EXAM_UPCOMING", examId + ":" + today,
 *         "Sua prova está chegando 📅", "Faltam 3 dias para o ENEM.", "/simulados");
 * }
 * }</pre>
 *
 * <h2>Garantias</h2>
 * <ul>
 *   <li><b>No-op sem chave VAPID</b> — retorna {@code false} e não lança (padrão Asaas/Brevo/R2).</li>
 *   <li><b>Dedup</b> — o par ({@code type}, {@code dedupKey}) é registrado em {@code notification_log}
 *       após o primeiro envio aceito; chamadas seguintes com o mesmo par não reenviam. Escolha o
 *       {@code dedupKey} como a "janela" da notificação (ex.: a data do dia). {@code null} = sem dedup.</li>
 *   <li><b>Limpeza</b> — assinatura que o push service responde 404/410 (expirada/revogada) é apagada.</li>
 *   <li>Envia para TODAS as assinaturas (navegadores) do usuário; falha em uma não impede as outras.</li>
 * </ul>
 *
 * Não é transacional de propósito: faz HTTP para fora, e cada operação de banco roda na própria
 * transação do repositório. Jobs são single-instance hoje (prod multi-instância: ShedLock).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebPushService {

    public static final int MAX_TITLE_LENGTH = 120;
    public static final int MAX_BODY_LENGTH = 300;

    private final WebPushClient client;
    private final WebPushSubscriptionRepository subscriptionRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public boolean isEnabled() {
        return client.isEnabled();
    }

    public WebPushPublicKeyResponse publicKey() {
        return new WebPushPublicKeyResponse(client.isEnabled(), client.publicKey());
    }

    // ── Assinaturas ────────────────────────────────────────────────────────

    /**
     * Salva (ou atualiza) a assinatura do navegador para o usuário logado. Upsert por endpoint: se
     * o navegador já estava assinado com outra conta, a assinatura passa para o usuário atual.
     */
    @Transactional
    public void subscribe(String userEmail, WebPushSubscriptionRequest request, String userAgent) {
        User user = findUser(userEmail);
        String endpoint = request.endpoint().trim();
        if (!client.isAllowedEndpoint(endpoint)) {
            throw BusinessException.badRequest("Endpoint de push não suportado");
        }
        validateKeys(request.keys());

        WebPushSubscription sub = subscriptionRepository.findByEndpoint(endpoint)
            .orElseGet(() -> WebPushSubscription.builder().endpoint(endpoint).build());
        sub.setUserId(user.getId());
        sub.setP256dh(request.keys().p256dh().trim());
        sub.setAuth(request.keys().auth().trim());
        sub.setUserAgent(truncate(userAgent, 500));
        subscriptionRepository.save(sub);
        log.info("event=web_push_subscribed user_id={}", user.getId());
    }

    /** Remove a assinatura deste navegador — só se pertencer ao usuário logado. Idempotente. */
    @Transactional
    public void unsubscribe(String userEmail, String endpoint) {
        User user = findUser(userEmail);
        subscriptionRepository.findByEndpoint(endpoint.trim())
            .filter(sub -> sub.getUserId().equals(user.getId()))
            .ifPresent(sub -> {
                subscriptionRepository.delete(sub);
                log.info("event=web_push_unsubscribed user_id={}", user.getId());
            });
    }

    // ── Envio ──────────────────────────────────────────────────────────────

    /**
     * Envia uma notificação para todos os navegadores do usuário.
     *
     * @param userId   destinatário
     * @param type     tipo da notificação (ex.: STREAK_AT_RISK) — vira o {@code tag} da notificação
     *                 no navegador (uma nova do mesmo tipo substitui a anterior)
     * @param dedupKey janela de dedup (ex.: "2026-11-02"); {@code null} = sem dedup
     * @param title    título (cortado em {@value #MAX_TITLE_LENGTH} caracteres)
     * @param body     texto (cortado em {@value #MAX_BODY_LENGTH} caracteres)
     * @param url      caminho interno a abrir no clique (ex.: "/dashboard"); precisa começar com "/"
     * @return {@code true} se ao menos um navegador aceitou a notificação
     */
    public boolean send(UUID userId, String type, String dedupKey, String title, String body, String url) {
        if (!client.isEnabled()) {
            log.debug("event=web_push_skipped reason=disabled user_id={} type={}", userId, type);
            return false;
        }
        if (dedupKey != null && notificationLogRepository.existsByUserIdAndTypeAndDedupKey(userId, type, dedupKey)) {
            log.debug("event=web_push_skipped reason=duplicate user_id={} type={} key={}", userId, type, dedupKey);
            return false;
        }
        List<WebPushSubscription> subscriptions = subscriptionRepository.findByUserId(userId);
        if (subscriptions.isEmpty()) {
            return false;
        }

        byte[] payload = buildPayload(type, title, body, url);
        int delivered = 0;
        for (WebPushSubscription sub : subscriptions) {
            if (deliverTo(sub, payload, userId, type)) {
                delivered++;
            }
        }

        if (delivered > 0 && dedupKey != null) {
            try {
                notificationLogRepository.save(NotificationLog.builder()
                    .userId(userId).type(type).dedupKey(dedupKey).sentAt(Instant.now()).build());
            } catch (DataIntegrityViolationException e) {
                // Corrida rara entre duas instâncias: a outra já registrou — nada a fazer.
                log.debug("event=web_push_log_duplicate user_id={} type={}", userId, type);
            }
        }
        log.info("event=web_push_sent user_id={} type={} delivered={} subscriptions={}",
            userId, type, delivered, subscriptions.size());
        return delivered > 0;
    }

    private boolean deliverTo(WebPushSubscription sub, byte[] payload, UUID userId, String type) {
        try {
            int status = client.deliver(sub, payload);
            if (status >= 200 && status < 300) {
                sub.setLastUsedAt(Instant.now());
                subscriptionRepository.save(sub);
                return true;
            }
            if (status == 404 || status == 410) {
                // Assinatura expirada/revogada pelo navegador: não adianta tentar de novo.
                subscriptionRepository.delete(sub);
                log.info("event=web_push_subscription_expired user_id={} status={}", userId, status);
            } else {
                log.warn("event=web_push_rejected user_id={} type={} status={}", userId, type, status);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("event=web_push_interrupted user_id={} type={}", userId, type);
        } catch (Exception e) {
            log.warn("event=web_push_failed user_id={} type={} error={}", userId, type, e.toString());
        }
        return false;
    }

    /** JSON lido pelo Service Worker ({@code push-sw.js}): title, body, url, tag. */
    byte[] buildPayload(String type, String title, String body, String url) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("title", truncate(title, MAX_TITLE_LENGTH));
        data.put("body", truncate(body, MAX_BODY_LENGTH));
        data.put("url", safeUrl(url));
        data.put("tag", type);
        try {
            return objectMapper.writeValueAsString(data).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar payload de push", e);
        }
    }

    /** Só caminhos internos ("/x") — evita open redirect pelo clique na notificação. */
    private static String safeUrl(String url) {
        if (url == null || !url.startsWith("/") || url.startsWith("//")) return "/dashboard";
        return url;
    }

    private static void validateKeys(WebPushSubscriptionRequest.Keys keys) {
        try {
            WebPushCrypto.decodePublicKey(WebPushCrypto.b64urlDecode(keys.p256dh()));
            if (WebPushCrypto.b64urlDecode(keys.auth()).length != 16) {
                throw BusinessException.badRequest("Chave auth da assinatura inválida");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw BusinessException.badRequest("Chaves da assinatura inválidas");
        }
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }

    private static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
