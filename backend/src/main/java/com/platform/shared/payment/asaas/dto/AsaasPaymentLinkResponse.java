package com.platform.shared.payment.asaas.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Resposta (parcial) do Asaas para payment links — apenas os campos que usamos. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AsaasPaymentLinkResponse(
    String id,
    String url,
    String externalReference
) {}
