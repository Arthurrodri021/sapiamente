package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ThreeParamLogisticTest {

    @Test
    void probability_isMonotonicIncreasingInTheta() {
        double prev = -1;
        for (double theta = -4; theta <= 4; theta += 0.5) {
            double p = ThreeParamLogistic.probability(theta, 1.2, 0.0, 0.2, 1.0);
            assertThat(p).isGreaterThan(prev);
            prev = p;
        }
    }

    @Test
    void probability_atThetaEqualsB_isHalfwayAboveGuessing() {
        // Em θ = b: P = c + (1-c)/2 = (1+c)/2.
        double c = 0.2;
        double p = ThreeParamLogistic.probability(0.5, 1.5, 0.5, c, 1.0);
        assertThat(p).isCloseTo((1 + c) / 2.0, within(1e-9));
    }

    @Test
    void probability_lowerAsymptoteIsGuessing_upperApproachesOne() {
        double c = 0.18;
        assertThat(ThreeParamLogistic.probability(-50, 1.0, 0.0, c, 1.0)).isCloseTo(c, within(1e-6));
        assertThat(ThreeParamLogistic.probability(50, 1.0, 0.0, c, 1.0)).isCloseTo(1.0, within(1e-6));
    }
}
