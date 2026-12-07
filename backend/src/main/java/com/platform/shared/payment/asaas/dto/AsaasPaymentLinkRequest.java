package com.platform.shared.payment.asaas.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

/**
 * Request de criação de payment link recorrente no Asaas (POST /paymentLinks).
 * billingType UNDEFINED + chargeType RECURRENT: o pagador escolhe a forma de pagamento
 * e preenche os próprios dados na página hospedada do Asaas (sem CPF na nossa base).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AsaasPaymentLinkRequest(
    String name,
    String description,
    String billingType,
    String chargeType,
    String subscriptionCycle,
    BigDecimal value,
    String externalReference,
    Integer dueDateLimitDays,
    Callback callback
) {
    public record Callback(String successUrl, boolean autoRedirect) {}
}
