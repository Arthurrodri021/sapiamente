package com.platform.modules.exams.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SimpleScoreStrategyTest {

    private final SimpleScoreStrategy strategy = new SimpleScoreStrategy();

    private ScoreInput input(int correct, int total) {
        return new ScoreInput(correct, total, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void calculate_31of45_is68dot89Percent() {
        ScoreResult result = strategy.calculate(input(31, 45));

        assertThat(result.percentage()).isEqualTo(68.89);
        assertThat(result.strategy()).isEqualTo("SIMPLE");
        assertThat(result.correctAnswers()).isEqualTo(31);
        assertThat(result.totalQuestions()).isEqualTo(45);
        assertThat(result.officialScore()).isFalse();
    }

    @Test
    void calculate_zeroCorrect_isZeroPercent() {
        assertThat(strategy.calculate(input(0, 45)).percentage()).isZero();
    }

    @Test
    void calculate_allCorrect_is100Percent() {
        assertThat(strategy.calculate(input(45, 45)).percentage()).isEqualTo(100.0);
    }

    @Test
    void calculate_zeroTotal_doesNotDivideByZero() {
        ScoreResult result = strategy.calculate(input(0, 0));

        assertThat(result.percentage()).isZero();
        assertThat(result.estimatedScoreMin()).isNull();
        assertThat(result.coherence()).isNull();
        assertThat(result.difficultyBreakdown()).isNull();
    }
}
