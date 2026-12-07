package com.platform.modules.profile.dto;

import java.util.List;

public record UserPreferencesResponse(
    boolean notifySimulados,
    boolean notifyStreak,
    boolean notifyAchievements,
    boolean darkMode,
    int questionsPerExam,
    String defaultDifficulty,
    List<String> focusSubjects,
    String preferredArea,
    String preferredExamType,
    boolean onboardingCompleted,
    boolean roletaTutorialSeen,
    String timeFormat,
    String digestFrequency,
    boolean notifyHearts,
    boolean notifyDailyChallenge,
    boolean notifyExams
) {}
