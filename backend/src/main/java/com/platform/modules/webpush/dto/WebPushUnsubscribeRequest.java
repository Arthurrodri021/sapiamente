package com.platform.modules.webpush.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Remove a assinatura deste navegador (identificada pelo endpoint). */
public record WebPushUnsubscribeRequest(@NotBlank @Size(max = 2048) String endpoint) {}
