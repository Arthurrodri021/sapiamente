package com.platform.modules.push.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Registro de um token de push do dispositivo. Enviado pelo app após obter o token do
 * FCM/APNs. {@code platform} é normalizado no serviço (ANDROID|IOS|WEB). {@code deviceId}
 * é opcional (ajuda a deduplicar por aparelho).
 */
public record RegisterPushTokenRequest(
    @NotBlank @Size(max = 4096) String token,
    @NotBlank @Size(max = 20) String platform,
    @Size(max = 200) String deviceId
) {}
