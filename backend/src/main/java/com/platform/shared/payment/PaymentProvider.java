package com.platform.shared.payment;

import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;

import java.math.BigDecimal;

/**
 * Abstração para integrações com gateways de pagamento.
 * Implementação de produção: AsaasPaymentProvider.
 * Futuro: MercadoPagoPaymentProvider, StripePaymentProvider.
 */
public interface PaymentProvider {

    CheckoutResponse createCheckout(String userId, CheckoutRequest request);

    /**
     * Checkout avulso (cobrança única) para compra de moedas. O crédito das moedas é feito
     * pelo webhook do gateway (externalReference marcado como COINS). Parâmetros primitivos
     * para não acoplar a abstração à entidade CoinPackage de modules.billing.
     */
    CheckoutResponse createCoinCheckout(String userEmail, String packageCode, String packageName, BigDecimal value);

    SubscriptionStatusResponse getSubscriptionStatus(String userId);

    void cancelSubscription(String userId, String subscriptionId);

    void handleWebhook(WebhookPayload payload);
}
