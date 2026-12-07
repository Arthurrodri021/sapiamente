package com.platform.modules.webpush.dto;

/** Chave pública VAPID para o {@code pushManager.subscribe}. {@code enabled=false} => push desligado no servidor. */
public record WebPushPublicKeyResponse(boolean enabled, String publicKey) {}
