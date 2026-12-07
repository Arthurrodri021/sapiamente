package com.platform.modules.powerup.dto;

/** Power-up concedido num level-up da trilha (splash de comemoração). */
public record PowerUpGrantDto(
    String grantId,
    String code,
    String name,
    String description,
    String icon,
    String rarity,
    int quantity,              // quantidade concedida agora (2 se Premium já dobrou)
    boolean canDoubleViaAd,    // Free pode dobrar assistindo AD
    boolean premiumAutoDoubled // Premium já recebeu dobrado (perk do plano)
) {}
