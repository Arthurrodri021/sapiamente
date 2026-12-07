package com.platform.modules.ads.dto;

/**
 * Resposta de POST /api/ads/reward/hearts: corações ganhos, o novo estado dos corações (mesmos
 * campos de GET /api/roleta/hearts) e quando o próximo vídeo libera.
 */
public record HeartsAdRewardResponse(
    int granted,
    int lives,
    int max,
    boolean blocked,
    String resetAt,
    long secondsToReset,
    boolean premium,
    long secondsUntilNextAd
) {}
