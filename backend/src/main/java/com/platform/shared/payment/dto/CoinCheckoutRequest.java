package com.platform.shared.payment.dto;

import jakarta.validation.constraints.NotBlank;

/** Pedido de compra de um pacote de moedas. */
public record CoinCheckoutRequest(
    @NotBlank String packageCode
) {}
