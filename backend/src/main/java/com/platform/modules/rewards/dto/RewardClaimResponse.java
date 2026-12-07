package com.platform.modules.rewards.dto;

import com.platform.modules.avatars.dto.AvatarPrize;
import com.platform.modules.powerup.dto.PowerUpPrize;

/**
 * Resultado de {@code POST /api/rewards/claim}. {@code claimed=false} quando já havia coletado hoje
 * (nada é creditado). Os campos de concessão refletem o que entrou nesta coleta.
 */
public record RewardClaimResponse(
    boolean claimed,
    int day,
    int coins,
    int xp,
    int vouchers,
    int hearts,
    boolean monthlyGift,
    int voucherBalance,
    int totalDays,
    /** Ícone ganho nesta coleta (quarta), ou null. */
    AvatarPrize avatar,
    /** Power-up ganho nesta coleta (quinta), ou null. */
    PowerUpPrize powerUp
) {}
