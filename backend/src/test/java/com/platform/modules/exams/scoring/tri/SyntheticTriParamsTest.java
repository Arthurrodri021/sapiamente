package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SyntheticTriParamsTest {

    @Test
    void difficultyToB_mapsBuckets() {
        assertThat(SyntheticTriParams.difficultyToB("EASY")).isEqualTo(-1.0);
        assertThat(SyntheticTriParams.difficultyToB("Fácil")).isEqualTo(-1.0);
        assertThat(SyntheticTriParams.difficultyToB("HARD")).isEqualTo(1.0);
        assertThat(SyntheticTriParams.difficultyToB("Difícil")).isEqualTo(1.0);
        assertThat(SyntheticTriParams.difficultyToB("MEDIUM")).isEqualTo(0.0);
        assertThat(SyntheticTriParams.difficultyToB(null)).isEqualTo(0.0);
    }

    @Test
    void item_isCalibratedWithNeutralDiscriminationAndGuessing() {
        TriItem item = SyntheticTriParams.item("q1", "HARD", true);
        assertThat(item.usable()).isTrue();
        assertThat(item.a()).isCloseTo(1.0, within(1e-9));
        assertThat(item.c()).isCloseTo(0.2, within(1e-9));
        assertThat(item.b()).isCloseTo(1.0, within(1e-9));
        assertThat(item.correct()).isTrue();
    }

    @Test
    void synthetic_preservesCoherence_sameCountDifferentPattern() {
        // Mesmo nº de acertos, padrões diferentes → notas diferentes (espírito da TRI mantido).
        TriScorer scorer = TriScorer.enemDefault();
        var easyRightHardWrong = java.util.List.of(
            SyntheticTriParams.item("a", "EASY", true), SyntheticTriParams.item("b", "EASY", true),
            SyntheticTriParams.item("c", "HARD", false), SyntheticTriParams.item("d", "HARD", false));
        var hardRightEasyWrong = java.util.List.of(
            SyntheticTriParams.item("a", "EASY", false), SyntheticTriParams.item("b", "EASY", false),
            SyntheticTriParams.item("c", "HARD", true), SyntheticTriParams.item("d", "HARD", true));

        double n1 = scorer.score(easyRightHardWrong).score();
        double n2 = scorer.score(hardRightEasyWrong).score();
        assertThat(Math.abs(n1 - n2)).isGreaterThan(1.0);
    }
}
