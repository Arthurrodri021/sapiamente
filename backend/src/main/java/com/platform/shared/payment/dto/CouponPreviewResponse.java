package com.platform.shared.payment.dto;

import java.time.LocalDate;

/** Preview de um cupom válido (o preço com desconto é calculado no cliente; benefícios diretos são resgatados na Loja). */
public record CouponPreviewResponse(
    String code,
    /** DISCOUNT | COINS | PREMIUM_DAYS | HEARTS | FREE_SIMULADO. */
    String type,
    /** % / moedas / dias / corações / vouchers, conforme o tipo. */
    int value,
    int discountPct,
    LocalDate validUntil
) {}
