package com.platform.modules.exams.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ScoreStrategyFactoryTest {

    private final SimpleScoreStrategy simple = new SimpleScoreStrategy();
    private final EnemApproximationStrategy enem = new EnemApproximationStrategy();
    private final ScoreStrategyFactory factory = new ScoreStrategyFactory(simple, enem);

    private ScoreInput withDifficultyData() {
        return new ScoreInput(3, 6, 2, 3, 1, 2, 0, 1);
    }

    private ScoreInput withoutDifficultyData() {
        return new ScoreInput(3, 6, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void select_enemExamWithDifficultyData_usesEnemApproximation() {
        assertThat(factory.select("ENEM", withDifficultyData())).isSameAs(enem);
    }

    @Test
    void select_enemTypeIsCaseInsensitive() {
        assertThat(factory.select("enem", withDifficultyData())).isSameAs(enem);
    }

    @Test
    void select_enemWithoutDifficultyData_fallsBackToSimple() {
        assertThat(factory.select("ENEM", withoutDifficultyData())).isSameAs(simple);
    }

    @Test
    void select_nonEnemOrNullType_usesSimple() {
        assertThat(factory.select("CUSTOM", withDifficultyData())).isSameAs(simple);
        assertThat(factory.select(null, withDifficultyData())).isSameAs(simple);
    }
}
