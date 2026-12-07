package com.platform.shared.payment.dto;

import java.time.Instant;

public record SubscriptionStatusResponse(
    String subscriptionId,
    String planId,
    String billingCycle,
    String status,
    Instant startsAt,
    Instant expiresAt,
    /** Onde a assinatura foi feita (ASAAS, GOOGLE_PLAY, ADMIN...). GOOGLE_PLAY é cancelada na Play Store. */
    String provider
) {}
