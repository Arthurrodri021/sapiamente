package com.platform.modules.powerup.dto;

/** Item do inventário de power-ups do usuário (com quantidade). */
public record PowerUpItemDto(
    String code,
    String name,
    String description,
    String icon,
    String rarity,
    int quantity
) {}
