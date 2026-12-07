package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class QuadratureGridTest {

    @Test
    void enemDefault_has40Nodes() {
        assertThat(QuadratureGrid.enemDefault().size()).isEqualTo(40);
    }

    @Test
    void weightsSumToOne() {
        QuadratureGrid grid = QuadratureGrid.enemDefault();
        double sum = 0;
        for (int q = 0; q < grid.size(); q++) sum += grid.weight(q);
        assertThat(sum).isCloseTo(1.0, within(1e-12));
    }

    @Test
    void nodesSpanRangeSymmetrically() {
        QuadratureGrid grid = QuadratureGrid.enemDefault();
        assertThat(grid.node(0)).isCloseTo(-4.0, within(1e-9));
        assertThat(grid.node(grid.size() - 1)).isCloseTo(4.0, within(1e-9));
    }

    @Test
    void priorWeightIsHeavierNearZero() {
        // A priori N(0,1) concentra massa perto de 0 — o nó central pesa mais que os extremos.
        QuadratureGrid grid = QuadratureGrid.enemDefault();
        assertThat(grid.weight(grid.size() / 2)).isGreaterThan(grid.weight(0));
    }
}
