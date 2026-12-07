package com.platform.shared.payment.dto;

public record CheckoutResponse(
    String checkoutUrl,
    String provider
) {}
