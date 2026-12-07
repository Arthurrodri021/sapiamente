package com.platform.shared.payment.dto;

import jakarta.validation.constraints.NotBlank;

public record CheckoutRequest(
    @NotBlank String planId,
    @NotBlank String provider,
    String couponCode
) {}
