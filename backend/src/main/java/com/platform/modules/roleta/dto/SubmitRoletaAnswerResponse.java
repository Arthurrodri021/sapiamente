package com.platform.modules.roleta.dto;

import com.platform.modules.powerup.dto.PowerUpGrantDto;
import com.platform.modules.powerup.dto.TrilhaProgressDto;
import com.platform.shared.service.UnlockedAchievement;

import java.util.List;

public record SubmitRoletaAnswerResponse(
    boolean correct,
    String correctOptionId,
    int xpEarned,
    int streak,
    int sessionXp,
    int sessionCoins,
    int livesRemaining,
    boolean livesBlocked,
    boolean diffLeveled,
    int newDiff,
    int totalAnswered,
    int totalCorrect,
    String heartsResetAt,   // ISO-8601 da próxima recarga (null = cheio/Premium)
    long secondsToReset,    // segundos até a recarga (0 = sem janela)
    List<UnlockedAchievement> unlockedAchievements,
    TrilhaProgressDto trilhaProgress,  // progresso do Nível da Trilha (HUD)
    PowerUpGrantDto powerUpGrant,      // power-up ganho neste acerto (null se não subiu de nível)
    String correctComment,             // comentário didático da alternativa correta (revisão inline)
    String selectedComment             // comentário da alternativa marcada (para explicar o erro)
) {}
