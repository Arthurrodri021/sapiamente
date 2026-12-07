package com.platform.modules.billing;

import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.coupons.CouponService;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.PaymentProvider;
import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.CouponPreviewResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingService {

    private final PaymentProvider paymentProvider;
    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final PlanRepository planRepository;
    private final EmailProvider emailProvider;
    private final CouponService couponService;
    private final Environment environment;
    private final CoinStoreService coinStoreService;

    /**
     * Inicia o checkout. Se vier {@code couponCode}, valida o cupom ANTES de criar o checkout
     * (cupom inválido/expirado/esgotado/já-usado bloqueia a operação). Fora de produção o resgate
     * é finalizado na hora (incrementa used_count + ledger); em produção, fica deferido para o
     * webhook PAYMENT_CONFIRMED (redeemDeferred, idempotente), espelhando a Loja de moedas.
     */
    @Transactional
    public CheckoutResponse createCheckout(String userId, CheckoutRequest request) {
        boolean hasCoupon = request.couponCode() != null && !request.couponCode().isBlank();
        User user = null;
        if (hasCoupon) {
            user = userRepository.findByEmail(userId).orElseThrow(() -> BusinessException.notFound("Usuário"));
            couponService.validate(request.couponCode(), user.getId()); // bloqueia se inválido
        }

        CheckoutResponse response = paymentProvider.createCheckout(userId, request);

        if (hasCoupon) {
            if (isLocalCredit()) {
                couponService.redeem(request.couponCode(), user.getId(), request.planId());
            } else {
                // Em produção o resgate é finalizado no webhook PAYMENT_CONFIRMED: o código viaja no
                // externalReference do payment link (AsaasPaymentProvider) e é resgatado em
                // activateSubscription. O desconto já é aplicado no valor do link pelo provider.
                log.info("event=coupon_redemption_deferred_gateway userId={} code={}",
                    user.getId(), request.couponCode());
            }
        }

        log.info("event=checkout_started userId={} planId={} coupon={}",
            userId, request.planId(), hasCoupon ? request.couponCode() : null);
        return response;
    }

    /** Valida um cupom para o usuário autenticado e devolve o preview (desconto). */
    @Transactional(readOnly = true)
    public CouponPreviewResponse previewCoupon(String email, String code) {
        User user = userRepository.findByEmail(email).orElseThrow(() -> BusinessException.notFound("Usuário"));
        Coupon coupon = couponService.validateAny(code, user.getId());
        return new CouponPreviewResponse(coupon.getCode(), coupon.getType().name(), coupon.getBenefitValue(),
            coupon.getDiscountPct(), coupon.getValidUntil());
    }

    /** Fora de produção o resgate é finalizado na hora; em prod exige o webhook do gateway. */
    private boolean isLocalCredit() {
        return !Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    /**
     * Status resolvido localmente (fonte de verdade: tabela subscriptions, alimentada
     * pelos webhooks do gateway) — não consulta o provider. Considera a assinatura
     * mais recente não-CANCELLED do usuário; sem assinatura => plano free.
     */
    @Transactional(readOnly = true)
    public SubscriptionStatusResponse getSubscriptionStatus(String userId) {
        return userRepository.findByEmail(userId)
            .flatMap(user -> subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId()))
            // Só assinatura em vigor (ACTIVE/PAST_DUE, não vencida). Cancelada, encerrada pelo
            // admin (INACTIVE) ou vencida => sem assinatura (plano free), consistente com o
            // PlanResolverService.
            .filter(Subscription::isCurrent)
            .map(this::toStatusResponse)
            .orElseGet(() -> new SubscriptionStatusResponse(null, "free", "NONE", "NONE", null, null, null));
    }

    private SubscriptionStatusResponse toStatusResponse(Subscription subscription) {
        String billingCycle = planRepository.findById(subscription.getPlanId())
            .map(Plan::getBillingCycle)
            .orElse("NONE");
        return new SubscriptionStatusResponse(
            subscription.getId().toString(),
            subscription.getPlanId(),
            billingCycle,
            subscription.getStatus(),
            subscription.getStartedAt(),
            subscription.getExpiresAt(),
            subscription.getProvider()
        );
    }

    @Transactional
    public void cancelSubscription(String userId, String subscriptionId) {
        UUID id;
        try {
            id = UUID.fromString(subscriptionId);
        } catch (IllegalArgumentException e) {
            throw BusinessException.notFound("Assinatura");
        }

        Subscription subscription = subscriptionRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Assinatura"));

        // Ownership: só o dono da assinatura pode cancelá-la.
        if (!subscription.getUser().getEmail().equals(userId)) {
            log.warn("event=subscription_cancel_forbidden userId={} subscriptionId={}", userId, subscriptionId);
            throw BusinessException.forbidden();
        }

        // Assinatura do Google Play só pode ser cancelada pelo usuário na Play Store; cancelar só
        // aqui deixaria o Google cobrando. O cancelamento chega depois pela notificação do Play.
        if (GooglePlayBillingService.PROVIDER.equals(subscription.getProvider())) {
            throw BusinessException.badRequest(
                "Assinatura feita pelo Google Play: cancele em Play Store > Pagamentos e assinaturas > Assinaturas.");
        }

        log.info("event=subscription_cancel_requested userId={} subscriptionId={}", userId, subscriptionId);
        // Repassa o id da assinatura NO GATEWAY (nulo se nunca pagou/mock — o provider pula a chamada remota).
        paymentProvider.cancelSubscription(userId, subscription.getProviderSubscriptionId());

        subscription.setStatus("CANCELLED");
        subscription.setCancelledAt(Instant.now());
        subscriptionRepository.save(subscription);
    }

    /**
     * Processa eventos de webhook do gateway de forma provider-agnóstica.
     * Webhooks de gateway são reentregues em caso de falha — por isso payloads inválidos,
     * usuários inexistentes e eventos desconhecidos são logados e ignorados (sem 500),
     * e o processamento é idempotente (o mesmo evento duas vezes não duplica assinatura).
     */
    @Transactional
    public void handleWebhook(WebhookPayload payload) {
        log.info("event=webhook_received providerEvent={} providerId={}", payload.event(), payload.providerId());
        // Abstração mantida: quando o gateway real chegar, o provider normaliza o payload externo.
        paymentProvider.handleWebhook(payload);

        if (payload.event() == null || payload.event().isBlank()) {
            log.warn("event=webhook_missing_event providerId={}", payload.providerId());
            return;
        }

        switch (payload.event()) {
            case "SUBSCRIPTION_CREATED", "PAYMENT_CONFIRMED" -> activateSubscription(payload);
            case "PAYMENT_FAILED" -> markPastDue(payload);
            case "SUBSCRIPTION_CANCELLED" -> cancelFromWebhook(payload);
            case "COINS_PURCHASED" -> creditCoins(payload);
            default -> log.info("event=webhook_event_ignored providerEvent={}", payload.event());
        }
    }

    /** COINS_PURCHASED: credita o pacote de moedas comprado no gateway (idempotente no CoinStoreService). */
    private void creditCoins(WebhookPayload payload) {
        User user = resolveUser(payload);
        if (user == null) {
            return;
        }
        Object packageCode = payload.metadata().get("coinPackage");
        if (packageCode == null || payload.providerId() == null) {
            log.warn("event=webhook_coins_missing_data providerId={} pkg={}", payload.providerId(), packageCode);
            return;
        }
        coinStoreService.creditFromWebhook(user, packageCode.toString(), payload.providerId());
    }

    /** SUBSCRIPTION_CREATED / PAYMENT_CONFIRMED: cria a assinatura ACTIVE ou reativa a existente. */
    private void activateSubscription(WebhookPayload payload) {
        User user = resolveUser(payload);
        if (user == null) {
            return;
        }

        Plan plan = payload.planId() == null
            ? null
            : planRepository.findById(payload.planId()).orElse(null);
        if (plan == null) {
            log.warn("event=webhook_plan_not_found providerEvent={} planId={}", payload.event(), payload.planId());
            return;
        }

        // Idempotência/reativação: reaproveita a assinatura mais recente do usuário para o plano.
        Subscription subscription = subscriptionRepository
            .findTopByUserIdAndPlanIdOrderByCreatedAtDesc(user.getId(), plan.getId())
            .orElseGet(() -> Subscription.builder().user(user).planId(plan.getId()).build());

        boolean reactivated = subscription.getId() != null;
        // Idempotência do e-mail: notifica em assinatura nova ou na transição PARA ACTIVE.
        // Não notifica na reentrega de um evento sobre assinatura JÁ ACTIVE (webhooks são
        // reentregues). OBS.: assinatura nova nasce com status default "ACTIVE", por isso a
        // checagem de "já estava ativa" só vale para assinatura existente (reactivated).
        boolean alreadyActive = reactivated && "ACTIVE".equals(subscription.getStatus());
        subscription.setStatus("ACTIVE");
        subscription.setCancelledAt(null);
        subscription.setExpiresAt(expiresAtFor(plan));
        if (payload.providerId() != null) {
            subscription.setProviderSubscriptionId(payload.providerId());
        }
        subscriptionRepository.save(subscription);

        log.info("event=subscription_activated_via_webhook userId={} planId={} reactivated={}",
            user.getId(), plan.getId(), reactivated);

        if (!alreadyActive) {
            // Resgate diferido do cupom (produção): finaliza na transição PARA ACTIVE. Idempotente
            // (não duplica em reentregas do webhook). O código vem no metadata do payload traduzido.
            Object couponCode = payload.metadata().get("couponCode");
            if (couponCode != null) {
                couponService.redeemDeferred(couponCode.toString(), user.getId(), plan.getId());
            }
            emailProvider.sendSubscriptionActivated(user.getEmail(), plan.getName());
        }
    }

    /** PAYMENT_FAILED: assinatura vai para PAST_DUE (acesso premium suspenso até novo PAYMENT_CONFIRMED). */
    private void markPastDue(WebhookPayload payload) {
        User user = resolveUser(payload);
        if (user == null) {
            return;
        }

        subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId())
            // Só assinatura em vigor vai para PAST_DUE — não ressuscita uma encerrada pelo admin.
            .filter(Subscription::isCurrent)
            .ifPresentOrElse(subscription -> {
                subscription.setStatus("PAST_DUE");
                subscriptionRepository.save(subscription);
                log.info("event=subscription_past_due userId={} subscriptionId={}",
                    user.getId(), subscription.getId());
            }, () -> log.warn("event=webhook_subscription_not_found providerEvent={} userId={}",
                payload.event(), user.getId()));
    }

    /** SUBSCRIPTION_CANCELLED: marca CANCELLED + cancelledAt. Idempotente se já estiver cancelada. */
    private void cancelFromWebhook(WebhookPayload payload) {
        User user = resolveUser(payload);
        if (user == null) {
            return;
        }

        subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId())
            .filter(subscription -> !"CANCELLED".equals(subscription.getStatus()))
            .ifPresentOrElse(subscription -> {
                subscription.setStatus("CANCELLED");
                subscription.setCancelledAt(Instant.now());
                subscriptionRepository.save(subscription);
                log.info("event=subscription_cancelled_via_webhook userId={} subscriptionId={}",
                    user.getId(), subscription.getId());
            }, () -> log.warn("event=webhook_subscription_not_found providerEvent={} userId={}",
                payload.event(), user.getId()));
    }

    /**
     * Resolve o usuário do payload. Retorna null (sem lançar) para payloads inválidos ou
     * usuários inexistentes: o endpoint de webhook deve responder 200 para evitar reentregas.
     */
    private User resolveUser(WebhookPayload payload) {
        if (payload.userId() == null || payload.userId().isBlank()) {
            log.warn("event=webhook_missing_user providerEvent={} providerId={}",
                payload.event(), payload.providerId());
            return null;
        }
        UUID userId;
        try {
            userId = UUID.fromString(payload.userId());
        } catch (IllegalArgumentException e) {
            log.warn("event=webhook_invalid_user providerEvent={} userId={}", payload.event(), payload.userId());
            return null;
        }
        return userRepository.findById(userId).orElseGet(() -> {
            log.warn("event=webhook_user_not_found providerEvent={} userId={}", payload.event(), payload.userId());
            return null;
        });
    }

    /** expiresAt derivado do ciclo do plano; ciclo NONE/desconhecido → sem expiração (null). */
    private Instant expiresAtFor(Plan plan) {
        String cycle = plan.getBillingCycle() == null ? "NONE" : plan.getBillingCycle();
        return switch (cycle) {
            case "MONTHLY" -> Instant.now().plus(30, ChronoUnit.DAYS);
            case "ANNUAL", "YEARLY" -> Instant.now().plus(365, ChronoUnit.DAYS);
            default -> null;
        };
    }
}
