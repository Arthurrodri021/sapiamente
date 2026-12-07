package com.platform.shared.payment.dto;

import java.util.HashMap;
import java.util.Map;

/**
 * Payload normalizado de webhook de pagamento — contrato interno provider-agnóstico.
 * Quando o gateway real (ex.: Asaas) for integrado, o PaymentProvider correspondente
 * apenas normaliza o payload externo para este formato antes do processamento interno.
 *
 * Eventos suportados: SUBSCRIPTION_CREATED, PAYMENT_CONFIRMED, PAYMENT_FAILED, SUBSCRIPTION_CANCELLED.
 */
public record WebhookPayload(
    String event,
    String providerId,
    String status,
    String userId,
    String planId,
    Map<String, Object> metadata
) {
    public WebhookPayload {
        if (metadata == null) metadata = new HashMap<>();
    }
}
