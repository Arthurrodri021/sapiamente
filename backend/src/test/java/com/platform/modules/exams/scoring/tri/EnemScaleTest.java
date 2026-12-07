package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EnemScaleTest {

    @Test
    void converts_thetaZeroToMean_thetaOneToMeanPlusSd() {
        EnemScale scale = EnemScale.enemDefault();
        assertThat(scale.toScore(0.0)).isCloseTo(500.0, within(1e-9));
        assertThat(scale.toScore(1.0)).isCloseTo(600.0, within(1e-9));
        assertThat(scale.toScore(-1.0)).isCloseTo(400.0, within(1e-9));
    }

    @Test
    void notIntrinsicallyClampedTo0_1000() {
        // A nota pode passar de 1000 ou ficar abaixo de 0 (depende dos itens) — TRI_REGRAS §4.
        EnemScale scale = EnemScale.enemDefault();
        assertThat(scale.toScore(6.0)).isGreaterThan(1000.0);
    }
}
