package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TriScorerTest {

    private final TriScorer scorer = TriScorer.enemDefault();

    private TriItem cal(double a, double b, double c, boolean correct) {
        return new TriItem("q", a, b, c, ItemStatus.CALIBRATED, correct);
    }

    @Test
    void coherence_sameNumberCorrect_differentPattern_yieldsDifferentScore() {
        // Núcleo da TRI: a nota depende de QUAIS itens foram acertados, não do total.
        // 3 itens fáceis (b=-1.5) + 3 difíceis (b=+1.5); ambos os candidatos acertam 3.
        List<TriItem> easyRightHardWrong = List.of(
            cal(1.5, -1.5, 0.2, true),  cal(1.5, -1.5, 0.2, true),  cal(1.5, -1.5, 0.2, true),
            cal(1.5,  1.5, 0.2, false), cal(1.5,  1.5, 0.2, false), cal(1.5,  1.5, 0.2, false));
        List<TriItem> hardRightEasyWrong = List.of(
            cal(1.5, -1.5, 0.2, false), cal(1.5, -1.5, 0.2, false), cal(1.5, -1.5, 0.2, false),
            cal(1.5,  1.5, 0.2, true),  cal(1.5,  1.5, 0.2, true),  cal(1.5,  1.5, 0.2, true));

        double notaCoerente = scorer.score(easyRightHardWrong).score();
        double notaIncoerente = scorer.score(hardRightEasyWrong).score();

        assertThat(Math.abs(notaCoerente - notaIncoerente)).isGreaterThan(1.0);
    }

    @Test
    void allCorrect_givesFiniteHighTheta_notInfinity() {
        // MLE daria θ=+∞ aqui; o EAP (bayesiano) mantém θ finito (TRI_REGRAS §3).
        List<TriItem> items = new ArrayList<>();
        for (double b = -2; b <= 2; b += 0.2) items.add(cal(1.2, b, 0.2, true));

        TriScore s = scorer.score(items);

        assertThat(Double.isFinite(s.theta())).isTrue();
        assertThat(Double.isFinite(s.score())).isTrue();
        assertThat(s.theta()).isGreaterThan(0.5);
        assertThat(s.psd()).isGreaterThan(0.0);
    }

    @Test
    void allWrong_givesFiniteLowTheta() {
        List<TriItem> items = new ArrayList<>();
        for (double b = -2; b <= 2; b += 0.2) items.add(cal(1.2, b, 0.2, false));

        TriScore s = scorer.score(items);

        assertThat(Double.isFinite(s.theta())).isTrue();
        assertThat(s.theta()).isLessThan(0.0);
    }

    @Test
    void moreCorrectInCoherentPattern_raisesScore() {
        List<TriItem> few = List.of(
            cal(1.3, -1.0, 0.2, true), cal(1.3, -0.5, 0.2, true),
            cal(1.3, 0.5, 0.2, false), cal(1.3, 1.0, 0.2, false));
        List<TriItem> more = List.of(
            cal(1.3, -1.0, 0.2, true), cal(1.3, -0.5, 0.2, true),
            cal(1.3, 0.5, 0.2, true), cal(1.3, 1.0, 0.2, false));

        assertThat(scorer.score(more).score()).isGreaterThan(scorer.score(few).score());
    }

    @Test
    void onlyCalibratedItemsEnterTheCalculation() {
        List<TriItem> items = List.of(
            cal(1.2, 0.0, 0.2, true),
            new TriItem("nc", null, null, null, ItemStatus.NOT_CALIBRATED, true),
            new TriItem("an", 1.0, 0.0, 0.2, ItemStatus.ANNULLED, true),
            new TriItem("bad", -1.0, 0.0, 0.2, ItemStatus.CALIBRATED, true)); // a<=0 → inválido

        TriScore s = scorer.score(items);

        assertThat(s.itemsUsed()).isEqualTo(1);   // só o primeiro é utilizável
        assertThat(s.totalItems()).isEqualTo(4);
    }

    @Test
    void noUsableItems_returnsMeanScore() {
        List<TriItem> items = List.of(
            new TriItem("nc", null, null, null, ItemStatus.NOT_CALIBRATED, true));

        TriScore s = scorer.score(items);

        assertThat(s.itemsUsed()).isZero();
        assertThat(s.theta()).isCloseTo(0.0, within(1e-9));
        assertThat(s.score()).isCloseTo(500.0, within(1e-9));
    }
}
