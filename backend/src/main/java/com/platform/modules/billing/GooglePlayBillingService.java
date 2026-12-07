package com.platform.modules.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.config.GooglePlayConfig;
import com.platform.modules.billing.entity.GooglePlayPurchase;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.dto.GooglePlayVerifyRequest;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.googleplay.GooglePlayApi;
import com.platform.shared.payment.googleplay.GooglePlayApiException;
import com.platform.shared.payment.googleplay.GooglePlaySubscription;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

/**
 * Assinatura Premium pelo Google Play Billing.
 *
 * O app compra no Play e manda o purchaseToken para {@link #verify}; o backend consulta o estado
 * real na Google Play Developer API (nunca confia no que o app diz), liga o token ao usuário,
 * cria/atualiza a linha em {@code subscriptions} (provider GOOGLE_PLAY, validade = expiryTime do
 * Google) e confirma a compra. Renovação, cancelamento, suspensão e estorno chegam pelas
 * notificações em tempo real (Pub/Sub) em {@link #handleNotification}, que também re-consultam a
 * API. Como o plano vem da tabela subscriptions, o Premium comprado no app vale na web também.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GooglePlayBillingService {

    public static final String PROVIDER = "GOOGLE_PLAY";
    /** Estado gravado na compra estornada (não existe na API: vem da notificação de estorno). */
    static final String STATE_REVOKED = "REVOKED";
    /** notificationType SUBSCRIPTION_REVOKED: estornada pelo Google/desenvolvedor, acesso sai na hora. */
    private static final int NOTIFICATION_REVOKED = 12;
    /** productType 1 = assinatura (voidedPurchaseNotification). */
    private static final int PRODUCT_TYPE_SUBSCRIPTION = 1;

    private final GooglePlayConfig config;
    private final GooglePlayApi api;
    private final GooglePlayPurchaseRepository purchaseRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PlanRepository planRepository;
    private final UserRepository userRepository;
    private final EmailProvider emailProvider;
    private final BillingService billingService;
    private final ObjectMapper objectMapper;
    private final Environment environment;

    /**
     * Confere uma compra feita no app e libera o Premium. Idempotente: o app chama de novo ao
     * restaurar compras (ex.: a internet caiu depois de pagar) sem duplicar nada.
     */
    @Transactional
    public SubscriptionStatusResponse verify(String email, GooglePlayVerifyRequest request) {
        if (!config.isEnabled()) {
            throw BusinessException.badRequest("Compras pelo Google Play estão indisponíveis no momento.");
        }
        User user = userRepository.findByEmail(email).orElseThrow(() -> BusinessException.notFound("Usuário"));
        String token = request.purchaseToken();

        purchaseRepository.findByPurchaseToken(token)
            .filter(p -> !p.getUser().getId().equals(user.getId()))
            .ifPresent(p -> {
                log.warn("event=google_play_token_other_user userId={} ownerId={}", user.getId(), p.getUser().getId());
                throw BusinessException.forbidden("Esta compra pertence a outra conta.");
            });

        GooglePlaySubscription gp;
        try {
            gp = api.getSubscription(token);
        } catch (GooglePlayApiException e) {
            if (e.isInvalidToken()) {
                log.warn("event=google_play_invalid_token userId={} status={}", user.getId(), e.status());
                throw BusinessException.badRequest("Compra não reconhecida pelo Google Play.");
            }
            throw unavailable();
        }

        if (gp == null || gp.productId() == null || !gp.productId().equals(request.productId())) {
            log.warn("event=google_play_product_mismatch userId={} sent={} actual={}",
                user.getId(), request.productId(), gp == null ? null : gp.productId());
            throw BusinessException.badRequest("Compra não corresponde ao produto informado.");
        }
        // O app envia o id do usuário como obfuscatedAccountId: impede usar a compra de outra conta.
        String owner = gp.obfuscatedAccountId();
        if (owner != null && !owner.equals(user.getId().toString())) {
            log.warn("event=google_play_account_mismatch userId={}", user.getId());
            throw BusinessException.forbidden("Esta compra pertence a outra conta.");
        }

        sync(user, token, gp);
        return billingService.getSubscriptionStatus(email);
    }

    /**
     * Notificação em tempo real do Google Play (push do Pub/Sub). O conteúdo só diz qual token
     * mudou: o estado é sempre re-consultado na API. Falha transitória na API lança exceção para
     * o Pub/Sub reenviar; o resto (teste, outro app, produto avulso) é ignorado com 200.
     */
    @Transactional
    public void handleNotification(String pushToken, JsonNode body) {
        verifyPushToken(pushToken);
        JsonNode data = decodeData(body);
        if (data == null) {
            return;
        }
        if (!config.getPackageName().equals(data.path("packageName").asText())) {
            log.warn("event=google_play_rtdn_other_package package={}", data.path("packageName").asText());
            return;
        }
        if (data.has("testNotification")) {
            log.info("event=google_play_rtdn_test");
            return;
        }

        JsonNode sub = data.path("subscriptionNotification");
        if (!sub.isMissingNode()) {
            String token = sub.path("purchaseToken").asText(null);
            int type = sub.path("notificationType").asInt();
            log.info("event=google_play_rtdn type={}", type);
            if (token == null) {
                return;
            }
            if (type == NOTIFICATION_REVOKED) {
                revoke(token);
                return;
            }
            resync(token);
            return;
        }

        JsonNode voided = data.path("voidedPurchaseNotification");
        if (!voided.isMissingNode() && voided.path("productType").asInt() == PRODUCT_TYPE_SUBSCRIPTION) {
            log.info("event=google_play_rtdn_voided");
            String token = voided.path("purchaseToken").asText(null);
            if (token != null) {
                revoke(token);
            }
            return;
        }
        log.info("event=google_play_rtdn_ignored");
    }

    /**
     * Re-consulta o token na API e atualiza a assinatura. Usado pelas notificações e pelo job de
     * renovação. O dono vem da compra já registrada ou, se a verificação do app nunca chegou, do
     * obfuscatedAccountId (id do usuário) que o app mandou ao comprar.
     */
    @Transactional
    public void resync(String token) {
        GooglePlaySubscription gp;
        try {
            gp = api.getSubscription(token);
        } catch (GooglePlayApiException e) {
            if (e.isInvalidToken()) {
                log.warn("event=google_play_resync_invalid_token status={}", e.status());
                return;
            }
            throw unavailable();
        }
        if (gp == null) {
            return;
        }
        User user = purchaseRepository.findByPurchaseToken(token)
            .map(GooglePlayPurchase::getUser)
            .orElseGet(() -> userFromAccountId(gp.obfuscatedAccountId()));
        if (user == null) {
            log.warn("event=google_play_resync_unknown_user");
            return;
        }
        sync(user, token, gp);
    }

    /** Aplica o estado do Google à compra e à assinatura local; confirma a compra se preciso. */
    private void sync(User user, String token, GooglePlaySubscription gp) {
        Plan plan = planRepository.findByGoogleProductId(gp.productId()).orElse(null);

        GooglePlayPurchase purchase = purchaseRepository.findByPurchaseToken(token)
            .orElseGet(() -> GooglePlayPurchase.builder().user(user).purchaseToken(token).build());
        purchase.setProductId(gp.productId());
        purchase.setPlanId(plan == null ? null : plan.getId());
        purchase.setOrderId(gp.latestOrderId());
        purchase.setLinkedPurchaseToken(gp.linkedPurchaseToken());
        purchase.setState(gp.subscriptionState() == null ? "UNKNOWN" : gp.subscriptionState());
        purchase.setExpiresAt(gp.expiryTime());
        purchase.setTestPurchase(gp.isTestPurchase());

        if (plan == null) {
            log.warn("event=google_play_unknown_product productId={} userId={}", gp.productId(), user.getId());
            purchaseRepository.save(purchase);
            return;
        }

        // Troca de plano ou nova assinatura após expirar: o token antigo deixa de valer.
        if (gp.linkedPurchaseToken() != null) {
            supersede(gp.linkedPurchaseToken());
        }

        String status = localStatus(gp.subscriptionState());
        Subscription subscription = purchase.getSubscription();
        if (subscription == null && status == null) {
            // Pagamento pendente (ainda não pago): só registra a compra.
            purchaseRepository.save(purchase);
            log.info("event=google_play_purchase_pending userId={} state={}", user.getId(), gp.subscriptionState());
            return;
        }
        if (subscription == null) {
            subscription = Subscription.builder()
                .user(user)
                .planId(plan.getId())
                .provider(PROVIDER)
                .providerSubscriptionId(token)
                .build();
        }
        boolean wasActive = subscription.getId() != null && "ACTIVE".equals(subscription.getStatus());
        String newStatus = status == null ? "EXPIRED" : status;
        subscription.setPlanId(plan.getId());
        subscription.setStatus(newStatus);
        subscription.setExpiresAt(gp.expiryTime());
        if ("ACTIVE".equals(newStatus)) {
            subscription.setCancelledAt(null);
        }
        subscriptionRepository.save(subscription);
        purchase.setSubscription(subscription);

        if (gp.needsAcknowledgement() && gp.grantsAccess()) {
            try {
                api.acknowledgeSubscription(gp.productId(), token);
                purchase.setAcknowledged(true);
            } catch (GooglePlayApiException e) {
                // Não bloqueia a liberação: o app tenta de novo ao restaurar compras e o job/notificação
                // reconsulta. Sem confirmação em 3 dias o Google estorna sozinho.
                log.warn("event=google_play_ack_failed userId={} status={}", user.getId(), e.status());
            }
        } else if (!gp.needsAcknowledgement()) {
            purchase.setAcknowledged(true);
        }
        purchaseRepository.save(purchase);

        log.info("event=google_play_synced userId={} planId={} state={} status={} test={}",
            user.getId(), plan.getId(), gp.subscriptionState(), newStatus, gp.isTestPurchase());
        if (!wasActive && "ACTIVE".equals(newStatus)) {
            emailProvider.sendSubscriptionActivated(user.getEmail(), plan.getName());
        }
    }

    /** Estorno: o Premium sai na hora (mesmo que a validade ainda não tenha vencido). */
    private void revoke(String token) {
        purchaseRepository.findByPurchaseToken(token).ifPresentOrElse(purchase -> {
            purchase.setState(STATE_REVOKED);
            Subscription subscription = purchase.getSubscription();
            if (subscription != null && !"CANCELLED".equals(subscription.getStatus())) {
                subscription.setStatus("CANCELLED");
                subscription.setCancelledAt(Instant.now());
                subscriptionRepository.save(subscription);
            }
            purchaseRepository.save(purchase);
            log.info("event=google_play_revoked userId={}", purchase.getUser().getId());
        }, () -> log.warn("event=google_play_revoke_unknown_token"));
    }

    /** Assinatura substituída por um token novo (troca de plano): encerra a antiga. */
    private void supersede(String oldToken) {
        purchaseRepository.findByPurchaseToken(oldToken).ifPresent(old -> {
            Subscription subscription = old.getSubscription();
            if (subscription != null && subscription.isCurrent()) {
                subscription.setStatus("INACTIVE");
                subscriptionRepository.save(subscription);
                log.info("event=google_play_superseded userId={}", old.getUser().getId());
            }
        });
    }

    /**
     * Estado do Google → status local. Cancelado (renovação desligada) e carência mantêm o acesso
     * até o vencimento; suspensa/pausada perde o acesso; pendente ainda não deu acesso (null).
     */
    static String localStatus(String googleState) {
        if (googleState == null) {
            return null;
        }
        return switch (googleState) {
            case GooglePlaySubscription.STATE_ACTIVE,
                 GooglePlaySubscription.STATE_IN_GRACE_PERIOD,
                 GooglePlaySubscription.STATE_CANCELED -> "ACTIVE";
            case GooglePlaySubscription.STATE_ON_HOLD,
                 GooglePlaySubscription.STATE_PAUSED -> "PAST_DUE";
            case GooglePlaySubscription.STATE_EXPIRED -> "EXPIRED";
            default -> null;
        };
    }

    private User userFromAccountId(String accountId) {
        if (accountId == null) {
            return null;
        }
        try {
            return userRepository.findById(UUID.fromString(accountId)).orElse(null);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private JsonNode decodeData(JsonNode body) {
        String data = body == null ? null : body.path("message").path("data").asText(null);
        if (data == null) {
            log.warn("event=google_play_rtdn_without_data");
            return null;
        }
        try {
            return objectMapper.readTree(Base64.getDecoder().decode(data));
        } catch (Exception e) {
            log.warn("event=google_play_rtdn_invalid_data error={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** Segredo da URL de push (?token=). Em prod, sem segredo configurado, rejeita (fail-closed). */
    private void verifyPushToken(String pushToken) {
        String secret = config.getRtdnToken();
        if (secret == null || secret.isBlank()) {
            if (Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
                log.error("event=google_play_rtdn_token_missing_prod — notificação rejeitada (fail-closed)");
                throw BusinessException.unauthorized("Notificações do Google Play não configuradas");
            }
            return;
        }
        boolean valid = pushToken != null && MessageDigest.isEqual(
            pushToken.getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            log.warn("event=google_play_rtdn_invalid_token");
            throw BusinessException.unauthorized("Notificação inválida");
        }
    }

    private static BusinessException unavailable() {
        return new BusinessException("Não foi possível confirmar a compra com o Google Play. Tente novamente.",
            HttpStatus.BAD_GATEWAY);
    }
}
