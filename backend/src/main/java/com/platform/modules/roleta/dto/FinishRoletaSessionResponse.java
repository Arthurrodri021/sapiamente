package com.platform.modules.roleta.dto;

import com.platform.shared.service.UnlockedAchievement;

import java.util.List;

public record FinishRoletaSessionResponse(
    String sessionId,
    String status,
    boolean abandoned,
    int totalAnswered,
    int totalCorrect,
    double accuracyPercent,
    int sessionXp,
    int sessionCoins,
    List<DiffStat> diffStats,
    boolean trailAdvanced,
    List<UnlockedAchievement> unlockedAchievements
) {
    public record DiffStat(
        String difficulty,
        int answered,
        int correct
    ) {}
}
