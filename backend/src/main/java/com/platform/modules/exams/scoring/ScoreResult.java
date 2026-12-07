package com.platform.modules.exams.scoring;

public record ScoreResult(
    String strategy,
    double percentage,
    int correctAnswers,
    int totalQuestions,
    boolean officialScore,
    Integer estimatedScoreMin,
    Integer estimatedScoreMax,
    String coherence,
    DifficultyBreakdown difficultyBreakdown
) {
    public record DifficultyBreakdown(
        int easyCorrect, int easyTotal,
        int mediumCorrect, int mediumTotal,
        int hardCorrect, int hardTotal
    ) {}
}
