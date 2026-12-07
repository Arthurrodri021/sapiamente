package com.platform.modules.ads.dto;

/**
 * Vídeo de corações (GET /api/ads/reward/hearts): se o próximo vídeo já está liberado e, se não,
 * quantos segundos faltam. O primeiro vídeo é liberado na hora; os seguintes esperam o intervalo.
 */
public record HeartsAdStatusResponse(
    boolean enabled,
    boolean available,
    long secondsUntilAvailable,
    int amount,
    int cooldownMinutes
) {}
