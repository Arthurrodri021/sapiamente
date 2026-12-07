package com.platform.modules.exams.scoring.tri;

import java.util.List;

/**
 * Estimador da proficiência θ por <b>EAP (Expected a Posteriori)</b> — o método do ENEM
 * (TRI_REGRAS §3). Calcula a média e o desvio-padrão da distribuição a posteriori de θ
 * sobre uma grade de quadratura com priori N(0,1).
 *
 * <p>Estabilidade numérica: a verossimilhança é acumulada em <b>log</b> e estabilizada por
 * log-sum-exp (subtrai o maior logL antes de exponenciar) — sem isso, com ~45 itens a
 * verossimilhança estoura para zero em todos os nós e o cálculo degenera em 0/0.
 */
public final class EapEstimator {

    /** Clamp de P para evitar log(0) (TRI_REGRAS §3.4). */
    private static final double EPS = 1e-12;

    private final QuadratureGrid grid;
    private final double d;

    public EapEstimator(QuadratureGrid grid, double d) {
        this.grid = grid;
        this.d = d;
    }

    /**
     * Estima θ e o PSD a partir das respostas aos itens calibrados. Lista vazia → θ=0 (média da
     * priori), PSD=1 (incerteza da priori), itensUsados=0.
     */
    public EapEstimation estimate(List<ItemResponse> responses) {
        int points = grid.size();
        if (responses.isEmpty()) {
            return new EapEstimation(0.0, 1.0, 0);
        }

        // 1) log-verossimilhança em cada nó da grade.
        double[] logLik = new double[points];
        double maxLogLik = Double.NEGATIVE_INFINITY;
        for (int q = 0; q < points; q++) {
            double theta = grid.node(q);
            double sum = 0.0;
            for (ItemResponse r : responses) {
                double p = ThreeParamLogistic.probability(theta, r.a(), r.b(), r.c(), d);
                p = Math.max(EPS, Math.min(1.0 - EPS, p));
                sum += r.correct() ? Math.log(p) : Math.log(1.0 - p);
            }
            logLik[q] = sum;
            if (sum > maxLogLik) {
                maxLogLik = sum;
            }
        }

        // 2) pesos posteriores não normalizados: exp(logL − maxLogL) · priori (log-sum-exp).
        double den = 0.0;
        double num = 0.0;
        double[] posterior = new double[points];
        for (int q = 0; q < points; q++) {
            double w = Math.exp(logLik[q] - maxLogLik) * grid.weight(q);
            posterior[q] = w;
            den += w;
            num += grid.node(q) * w;
        }
        double theta = num / den;

        // 3) PSD = desvio-padrão da posteriori.
        double var = 0.0;
        for (int q = 0; q < points; q++) {
            double diff = grid.node(q) - theta;
            var += diff * diff * posterior[q];
        }
        var /= den;
        double psd = Math.sqrt(Math.max(0.0, var));

        return new EapEstimation(theta, psd, responses.size());
    }
}
