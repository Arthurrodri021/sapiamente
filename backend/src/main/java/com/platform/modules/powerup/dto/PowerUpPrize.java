package com.platform.modules.powerup.dto;

/** Power-up ganho fora da trilha (ex.: prêmio diário de quinta). */
public record PowerUpPrize(String code, String name, String description, String icon, String rarity, int quantity) {}
