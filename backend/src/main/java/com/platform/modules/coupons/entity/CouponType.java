package com.platform.modules.coupons.entity;

/** Tipo de benefício de um cupom. */
public enum CouponType {
    /** % de desconto no checkout de um plano pago. */
    DISCOUNT,
    /** Moedas creditadas no saldo. */
    COINS,
    /** Dias de Premium (cortesia com expiração). */
    PREMIUM_DAYS,
    /** Corações (só plano Free; Premium já é ilimitado). */
    HEARTS,
    /** Vouchers de simulado grátis. */
    FREE_SIMULADO
}
