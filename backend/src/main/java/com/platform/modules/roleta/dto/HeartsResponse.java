package com.platform.modules.roleta.dto;

/** Estado dos corações do usuário (HUD da Roleta e contador na tela de Planos). */
public record HeartsResponse(
    int lives,
    int max,
    boolean blocked,
    String resetAt,        // ISO-8601 (null = cheio / Premium)
    long secondsToReset,   // segundos até a recarga
    boolean premium
) {}
