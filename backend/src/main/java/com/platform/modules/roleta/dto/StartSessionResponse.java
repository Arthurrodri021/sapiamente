package com.platform.modules.roleta.dto;

import com.platform.modules.powerup.dto.TrilhaProgressDto;

import java.util.List;

public record StartSessionResponse(
    String sessionId,
    String trilhaId,
    String status,
    int diff,
    int consecutivos,
    int sessionXp,
    int sessionCoins,
    int livesRemaining,
    int totalAnswered,
    int totalCorrect,
    boolean livesGate,
    int maxLives,
    List<String> usedQuestionIds,
    boolean heartsBlocked,   // Free sem corações ao (re)abrir a sessão
    String heartsResetAt,    // ISO-8601 da próxima recarga (null = cheio/Premium)
    long secondsToReset,     // segundos até a recarga (0 = sem janela)
    TrilhaProgressDto trilhaProgress // Nível da Trilha ao (re)abrir — HUD já correto antes da 1ª resposta
) {}
