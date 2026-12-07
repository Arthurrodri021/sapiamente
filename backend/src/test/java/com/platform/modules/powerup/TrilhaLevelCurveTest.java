package com.platform.modules.powerup;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrilhaLevelCurveTest {

    @Test
    void curvaComecaEm5ECresce1PorNivel() {
        assertThat(TrilhaLevelCurve.requiredForLevel(1)).isEqualTo(5);
        assertThat(TrilhaLevelCurve.requiredForLevel(2)).isEqualTo(6);
        assertThat(TrilhaLevelCurve.requiredForLevel(3)).isEqualTo(7);
        assertThat(TrilhaLevelCurve.requiredForLevel(9)).isEqualTo(13);
    }

    @Test
    void curvaEstabilizaNoTeto13() {
        assertThat(TrilhaLevelCurve.requiredForLevel(10)).isEqualTo(13);
        assertThat(TrilhaLevelCurve.requiredForLevel(50)).isEqualTo(13);
        assertThat(TrilhaLevelCurve.requiredForLevel(100)).isEqualTo(13);
    }

    @Test
    void nivelInvalidoNormalizaPara1() {
        assertThat(TrilhaLevelCurve.requiredForLevel(0)).isEqualTo(5);
        assertThat(TrilhaLevelCurve.requiredForLevel(-3)).isEqualTo(5);
    }
}
