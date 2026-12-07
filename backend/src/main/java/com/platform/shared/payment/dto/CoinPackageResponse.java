package com.platform.shared.payment.dto;

import java.math.BigDecimal;

/** Pacote de moedas exibido na Loja (tela de Planos). */
public record CoinPackageResponse(
    String code,
    String name,
    int coins,
    int bonus,
    int total,
    BigDecimal price
) {}
