package com.platform.modules.coupons.dto;

import com.platform.modules.coupons.entity.CouponType;

import java.time.Instant;

/** Resultado do resgate de um cupom de benefício direto na Loja. */
public record CouponRedeemResponse(
    String code,
    CouponType type,
    int value,
    /** Mensagem pronta para exibir ao usuário. */
    String message,
    /** Fim do Premium concedido (só PREMIUM_DAYS). */
    Instant premiumUntil
) {}
