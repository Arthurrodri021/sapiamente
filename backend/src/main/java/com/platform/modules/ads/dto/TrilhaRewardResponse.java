package com.platform.modules.ads.dto;

/** Resposta de POST /api/ads/reward/trilha: moedas ganhas e o novo saldo. */
public record TrilhaRewardResponse(int coins, int balance) {}
