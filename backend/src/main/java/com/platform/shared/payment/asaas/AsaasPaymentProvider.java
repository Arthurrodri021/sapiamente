package com.platform.shared.payment.asaas;

import com.platform.config.AsaasConfig;
import com.platform.modules.coupons.CouponService;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.PaymentProvider;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkRequest;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkResponse;
import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Integração real com o gateway Asaas via payment links recorrentes.
 * Ativo apenas quando platform.asaas.api-key está preenchida; @Primary para
 * vencer o MockPaymentProvider no perfil dev quando a chave existir.
 */
@Slf4j
@Component
@Primary
@Conditional(AsaasEnabledCondition.class)
@RequiredArgsConstructor
public class AsaasPaymentProvider implements PaymentProvider {

    private static final String PROVIDER = "ASAAS";
    private static final int DUE_DATE_LIMIT_DAYS = 3;
    /** Marcador da 3ª parte do externalReference que identifica uma compra de moedas. */
    private static final String COINS_MARKER = "COINS";

    private final AsaasApi asaasApi;
    private final AsaasConfig asaasConfig;
    private final UserRepository userRepository;
    private final PlanRepository planRepository;
    private final CouponService couponService;

    @Override
    public CheckoutResponse createCheckout(String userId, CheckoutRequest request) {
        User user = userRepository.findByEmail(userId)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        Plan plan = planRepository.findById(request.planId())
            .filter(Plan::isActive)
            .orElseThrow(() -> BusinessException.badRequest("Plano inválido para checkout"));

        String subscriptionCycle = subscriptionCycleFor(plan);

        // Cupom: aplica o desconto no valor cobrado e carrega o código no externalReference para
        // o webhook finalizar o resgate (BillingService já validou o cupom antes do checkout).
        BigDecimal price = plan.getPrice();
        String couponCode = null;
        if (request.couponCode() != null && !request.couponCode().isBlank()) {
            Coupon coupon = couponService.validate(request.couponCode(), user.getId());
            price = couponService.applyDiscount(price, coupon);
            couponCode = coupon.getCode();
        }
        String externalReference = buildExternalReference(user, plan, couponCode);

        AsaasPaymentLinkRequest linkRequest = buildLinkRequest(plan, subscriptionCycle, price, externalReference,
            new AsaasPaymentLinkRequest.Callback(asaasConfig.getSuccessUrl(), true));

        AsaasPaymentLinkResponse link;
        try {
            link = asaasApi.createPaymentLink(linkRequest);
        } catch (AsaasCallbackNotAllowedException e) {
            // Conta sem site cadastrado no Asaas: cria o link sem retorno automático.
            // A assinatura é ativada pelo webhook de qualquer forma.
            link = asaasApi.createPaymentLink(buildLinkRequest(plan, subscriptionCycle, price, externalReference, null));
        }
        log.info("event=asaas_checkout_created userId={} planId={} coupon={} value={}",
            user.getId(), plan.getId(), couponCode, price);
        return new CheckoutResponse(link.url(), PROVIDER);
    }

    /**
     * Checkout avulso (cobrança única) para compra de um pacote de moedas. Cria um payment link
     * DETACHED com externalReference = "userId|packageCode|COINS"; o crédito das moedas acontece
     * no webhook PAYMENT_CONFIRMED (idempotente, no CoinStoreService).
     */
    @Override
    public CheckoutResponse createCoinCheckout(String userEmail, String packageCode, String packageName, BigDecimal value) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        String externalReference = user.getId() + "|" + packageCode + "|" + COINS_MARKER;

        AsaasPaymentLinkResponse link;
        try {
            link = asaasApi.createPaymentLink(buildCoinLinkRequest(packageName, value, externalReference,
                new AsaasPaymentLinkRequest.Callback(coinSuccessUrl(), true)));
        } catch (AsaasCallbackNotAllowedException e) {
            // Conta sem site cadastrado no Asaas: cria o link sem retorno automático (webhook credita mesmo assim).
            link = asaasApi.createPaymentLink(buildCoinLinkRequest(packageName, value, externalReference, null));
        }
        log.info("event=asaas_coin_checkout_created userId={} pkg={} value={}", user.getId(), packageCode, value);
        return new CheckoutResponse(link.url(), PROVIDER);
    }

    /** externalReference = "userId|planId" ou "userId|planId|couponCode" (cupom opcional). */
    private String buildExternalReference(User user, Plan plan, String couponCode) {
        String base = user.getId() + "|" + plan.getId();
        return (couponCode == null || couponCode.isBlank()) ? base : base + "|" + couponCode;
    }

    private AsaasPaymentLinkRequest buildLinkRequest(Plan plan, String subscriptionCycle, BigDecimal value,
                                                     String externalReference,
                                                     AsaasPaymentLinkRequest.Callback callback) {
        return new AsaasPaymentLinkRequest(
            plan.getName(),
            "Assinatura " + plan.getName(),
            "UNDEFINED",
            "RECURRENT",
            subscriptionCycle,
            value,
            externalReference,
            DUE_DATE_LIMIT_DAYS,
            callback
        );
    }

    /** Payment link avulso (DETACHED, sem ciclo) para compra única de moedas. */
    private AsaasPaymentLinkRequest buildCoinLinkRequest(String packageName, BigDecimal value,
                                                         String externalReference,
                                                         AsaasPaymentLinkRequest.Callback callback) {
        return new AsaasPaymentLinkRequest(
            packageName,
            "Compra de moedas — " + packageName,
            "UNDEFINED",
            "DETACHED",
            null,               // avulso: sem subscriptionCycle
            value,
            externalReference,
            DUE_DATE_LIMIT_DAYS,
            callback
        );
    }

    /** URL de retorno do checkout de moedas: acrescenta coins=1 para o front atualizar o saldo (não a assinatura). */
    private String coinSuccessUrl() {
        String base = asaasConfig.getSuccessUrl();
        return base + (base.contains("?") ? "&" : "?") + "coins=1";
    }

    /**
     * Status de assinatura é resolvido localmente pelo BillingService (fonte de verdade:
     * tabela subscriptions, alimentada pelos webhooks). Mantido na interface por compatibilidade.
     */
    @Override
    public SubscriptionStatusResponse getSubscriptionStatus(String userId) {
        throw new UnsupportedOperationException(
            "Status de assinatura é resolvido pelo BillingService, não pelo gateway");
    }

    /**
     * Cancela a assinatura no Asaas. Decisão: o cancelamento local é soberano —
     * falha remota é logada como warn e não impede o cancelamento na nossa base.
     *
     * @param providerSubscriptionId id da assinatura NO ASAAS (não o UUID interno);
     *                               nulo quando o usuário nunca pagou (ou veio do mock).
     */
    @Override
    public void cancelSubscription(String userId, String providerSubscriptionId) {
        if (providerSubscriptionId == null || providerSubscriptionId.isBlank()) {
            log.info("event=asaas_cancel_skipped reason=no_provider_subscription userId={}", userId);
            return;
        }
        try {
            asaasApi.deleteSubscription(providerSubscriptionId);
            log.info("event=asaas_subscription_cancelled userId={} providerSubscriptionId={}",
                userId, providerSubscriptionId);
        } catch (Exception e) {
            log.warn("event=asaas_cancel_remote_failed userId={} providerSubscriptionId={} error={}",
                userId, providerSubscriptionId, e.getMessage());
        }
    }

    /** No-op: a tradução do payload nativo do Asaas acontece no AsaasWebhookTranslator/controller. */
    @Override
    public void handleWebhook(WebhookPayload payload) {
        log.debug("event=asaas_webhook_provider_noop providerEvent={} providerId={}",
            payload.event(), payload.providerId());
    }

    /** MONTHLY → MONTHLY; ANNUAL/YEARLY → YEARLY; NONE (free) ou desconhecido → checkout inválido. */
    private String subscriptionCycleFor(Plan plan) {
        String cycle = plan.getBillingCycle() == null ? "NONE" : plan.getBillingCycle();
        return switch (cycle) {
            case "MONTHLY" -> "MONTHLY";
            case "ANNUAL", "YEARLY" -> "YEARLY";
            default -> throw BusinessException.badRequest("Plano inválido para checkout");
        };
    }
}
