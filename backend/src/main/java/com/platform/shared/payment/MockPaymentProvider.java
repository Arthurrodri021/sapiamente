package com.platform.shared.payment;

import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Implementação mock de PaymentProvider para ambientes dev/test e para o
 * soft-launch em produção sem gateway (sem ASAAS_API_KEY). Nenhuma cobrança
 * real é realizada. Quando o Asaas é ativado (ASAAS_API_KEY presente),
 * {@code AsaasPaymentProvider} é @Primary e assume; este mock fica de fallback.
 */
@Slf4j
@Component
@Profile({"dev", "test", "default", "prod"})
public class MockPaymentProvider implements PaymentProvider {

    @Override
    public CheckoutResponse createCheckout(String userId, CheckoutRequest request) {
        log.info("event=payment_mock type=checkout userId={} planId={}", userId, request.planId());
        return new CheckoutResponse(
            "https://mock-gateway.example/checkout/MOCK_SESSION_" + userId,
            "MOCK"
        );
    }

    @Override
    public CheckoutResponse createCoinCheckout(String userEmail, String packageCode, String packageName, BigDecimal value) {
        // Sem gateway real: em dev/test a Loja credita localmente (CoinStoreService), então este método
        // não é chamado. Em prod sem ASAAS_API_KEY, a compra por gateway não é suportada.
        log.warn("event=payment_mock type=coin_checkout_unavailable pkg={}", packageCode);
        throw BusinessException.badRequest(
            "Compra de moedas pelo gateway não está habilitada neste ambiente.");
    }

    @Override
    public SubscriptionStatusResponse getSubscriptionStatus(String userId) {
        log.info("event=payment_mock type=subscription_status userId={}", userId);
        return new SubscriptionStatusResponse(
            null,
            "FREE",
            "NONE",
            "ACTIVE",
            null,
            null,
            "MOCK"
        );
    }

    @Override
    public void cancelSubscription(String userId, String subscriptionId) {
        log.info("event=payment_mock type=cancel_subscription userId={} subscriptionId={}", userId, subscriptionId);
    }

    @Override
    public void handleWebhook(WebhookPayload payload) {
        log.info("event=payment_mock type=webhook event={} providerId={}", payload.event(), payload.providerId());
    }
}
