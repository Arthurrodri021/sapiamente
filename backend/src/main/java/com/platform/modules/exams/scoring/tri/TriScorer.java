package com.platform.modules.exams.scoring.tri;

import java.util.List;

/**
 * Orquestra o cálculo da nota TRI (TRI_REGRAS §0): filtra os itens utilizáveis (CALIBRADO),
 * monta o vetor de respostas, estima θ por EAP e converte para a escala do ENEM.
 *
 * <p>Imutável e reutilizável. O {@code D} (constante de escala) deve ser o MESMO da calibração
 * dos parâmetros carregados (TRI_REGRAS §1, REGRA D).
 */
public final class TriScorer {

    private final EapEstimator estimator;
    private final EnemScale scale;

    public TriScorer(QuadratureGrid grid, double d, EnemScale scale) {
        this.estimator = new EapEstimator(grid, d);
        this.scale = scale;
    }

    /** Configuração padrão do ENEM: 40 nós, D=1.0 (métrica dos NU_PARAM do INEP), escala (500,100). */
    public static TriScorer enemDefault() {
        return new TriScorer(QuadratureGrid.enemDefault(), 1.0, EnemScale.enemDefault());
    }

    /**
     * Calcula a nota TRI da área. Itens NÃO_CALIBRADO/ANULADO são ignorados (não contam como
     * acerto nem erro). Sem nenhum item utilizável, retorna nota = média da escala (θ=0).
     */
    public TriScore score(List<TriItem> items) {
        List<ItemResponse> responses = items.stream()
            .filter(TriItem::usable)
            .map(i -> new ItemResponse(i.a(), i.b(), i.c(), i.correct()))
            .toList();

        EapEstimation eap = estimator.estimate(responses);
        double nota = round1(scale.toScore(eap.theta()));
        return new TriScore(eap.theta(), eap.psd(), nota, eap.itemsUsed(), items.size());
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
