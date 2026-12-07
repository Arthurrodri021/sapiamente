package com.platform.modules.dashboard.dto;

import java.util.List;

public record DashboardResponse(
    UserInfo user,
    Summary summary,
    List<String> weakSubjects,
    String strongSubject,
    List<RecentAttempt> recentAttempts,
    List<AchievementDto> achievements,
    List<TrailNodeDto> trail,
    List<RecentAttempt> performanceHistory,
    String performanceTrend,
    /** Seção de estudo atual (VESTIBULAR, OAB, ...); "" = todas. Alimenta o seletor da Trilha. */
    String sectionId
) {
    public record UserInfo(
        String name,
        String plan,
        int level,
        int xp,
        int streakDays,
        int coins,
        int lives,
        int livesMax,
        int xpToNextLevel,
        int levelThreshold,
        int longestStreak
    ) {}

    public record Summary(
        int completedAttempts,
        double averageAccuracy,
        double averageTimePerQuestionSeconds,
        long totalStudySeconds
    ) {}

    public record RecentAttempt(
        String attemptId,
        String examTitle,
        double percentage,
        String finishedAt
    ) {}

    public record AchievementDto(
        String code,
        String name,
        String icon,
        int xpReward,
        boolean unlocked,
        String description,
        String unlockedAt
    ) {}

    /**
     * Nó da trilha de progresso = uma trilha jogável (PD-3.1). {@code code} é o id da trilha
     * (deep-link), {@code unlockXp} o XP total que a libera (0 = sempre). O {@code state} é um
     * snapshot ({@code DONE|CURRENT|LOCKED}); o front recalcula ao vivo pelo XP + subníveis.
     */
    public record TrailNodeDto(
        String code,
        String label,
        String emoji,
        int position,
        int unlockXp,
        String state
    ) {}
}
