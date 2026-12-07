package com.platform.modules.exams.scoring;

public record ScoreInput(
    int correct,
    int total,
    int easyCorrect,
    int easyTotal,
    int mediumCorrect,
    int mediumTotal,
    int hardCorrect,
    int hardTotal
) {
    public boolean hasDifficultyData() {
        return easyTotal + mediumTotal + hardTotal > 0;
    }
}
