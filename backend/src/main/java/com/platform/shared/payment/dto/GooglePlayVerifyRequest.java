package com.platform.shared.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Compra feita no app pelo Google Play, enviada para o backend conferir e liberar o Premium. */
public record GooglePlayVerifyRequest(
    @NotBlank @Size(max = 100) String productId,
    @NotBlank @Size(max = 4096) String purchaseToken
) {}
