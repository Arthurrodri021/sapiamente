package com.platform.modules.webpush.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Assinatura enviada pelo navegador — mesmo formato de {@code PushSubscription.toJSON()}:
 * {@code {endpoint, expirationTime, keys: {p256dh, auth}}} ({@code expirationTime} é ignorado).
 */
public record WebPushSubscriptionRequest(
    @NotBlank @Size(max = 2048) String endpoint,
    @NotNull @Valid Keys keys
) {
    public record Keys(
        @NotBlank @Size(max = 200) String p256dh,
        @NotBlank @Size(max = 100) String auth
    ) {}
}
