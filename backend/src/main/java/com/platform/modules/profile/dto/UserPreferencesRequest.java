package com.platform.modules.profile.dto;

import java.util.List;

public record UserPreferencesRequest(
    boolean notifySimulados,
    boolean notifyStreak,
    boolean notifyAchievements,
    boolean darkMode,
    int questionsPerExam,
    String defaultDifficulty,
    List<String> focusSubjects,
    String timeFormat,
    String digestFrequency,
    // Nullable de propósito: clientes antigos (app mobile) não enviam esses campos — null mantém o valor salvo.
    Boolean notifyHearts,
    Boolean notifyDailyChallenge,
    Boolean notifyExams
) {}
