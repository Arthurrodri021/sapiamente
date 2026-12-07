package com.platform.modules.exams.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EnemApproximationStrategyTest {

    private final EnemApproximationStrategy strategy = new EnemApproximationStrategy();

    @Test
    void calculate_coherentPattern_isHighCoherenceWithBoostedRange() {
        // Acerta todas as fáceis e médias, erra as difíceis → padrão coerente
        ScoreInput input = new ScoreInput(15, 20, 10, 10, 5, 5, 0, 5);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.strategy()).isEqualTo("ENEM_APPROXIMATION");
        assertThat(result.coherence()).isEqualTo("HIGH");
        assertThat(result.percentage()).isEqualTo(75.0);
        assertThat(result.officialScore()).isFalse();
        // base = 300 + 0.75*600 = 750; HIGH +30 → centro 780 → faixa [755, 805]
        assertThat(result.estimatedScoreMin()).isEqualTo(755);
        assertThat(result.estimatedScoreMax()).isEqualTo(805);
    }

    @Test
    void calculate_hitsHardButMissesEasy_isLowCoherenceWithPenalizedRange() {
        // Erra todas as fáceis e acerta todas as difíceis → padrão incoerente (chute)
        ScoreInput input = new ScoreInput(10, 20, 0, 10, 0, 0, 10, 10);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.coherence()).isEqualTo("LOW");
        assertThat(result.percentage()).isEqualTo(50.0);
        // base = 300 + 0.5*600 = 600; LOW −30 → centro 570 → faixa [545, 595]
        assertThat(result.estimatedScoreMin()).isEqualTo(545);
        assertThat(result.estimatedScoreMax()).isEqualTo(595);
    }

    @Test
    void calculate_mixedPattern_isMediumCoherence() {
        // acerta todas as fáceis e erra as difíceis: score 10*1.0/20 = 0.5 → MEDIUM
        ScoreInput input = new ScoreInput(10, 20, 10, 10, 0, 0, 0, 10);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.coherence()).isEqualTo("MEDIUM");
    }

    @Test
    void calculate_perfectScore_rangeIsClampedAt900() {
        ScoreInput input = new ScoreInput(20, 20, 10, 10, 5, 5, 5, 5);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.percentage()).isEqualTo(100.0);
        assertThat(result.estimatedScoreMax()).isLessThanOrEqualTo(900);
        assertThat(result.estimatedScoreMin()).isLessThanOrEqualTo(result.estimatedScoreMax());
    }

    @Test
    void calculate_zeroScore_rangeNeverGoesBelow300() {
        ScoreInput input = new ScoreInput(0, 20, 0, 10, 0, 5, 0, 5);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.percentage()).isZero();
        assertThat(result.estimatedScoreMin()).isGreaterThanOrEqualTo(300);
    }

    @Test
    void calculate_exposesDifficultyBreakdown() {
        ScoreInput input = new ScoreInput(3, 6, 2, 3, 1, 2, 0, 1);

        ScoreResult result = strategy.calculate(input);

        assertThat(result.difficultyBreakdown()).isNotNull();
        assertThat(result.difficultyBreakdown().easyCorrect()).isEqualTo(2);
        assertThat(result.difficultyBreakdown().easyTotal()).isEqualTo(3);
        assertThat(result.difficultyBreakdown().mediumCorrect()).isEqualTo(1);
        assertThat(result.difficultyBreakdown().hardTotal()).isEqualTo(1);
    }

    @Test
    void calculate_zeroTotal_isSafeMediumCoherence() {
        ScoreResult result = strategy.calculate(new ScoreInput(0, 0, 0, 0, 0, 0, 0, 0));

        assertThat(result.percentage()).isZero();
        assertThat(result.coherence()).isEqualTo("MEDIUM");
    }
}
