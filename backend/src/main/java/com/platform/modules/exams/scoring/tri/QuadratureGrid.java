package com.platform.modules.exams.scoring.tri;

/**
 * Grade de quadratura para o EAP (TRI_REGRAS §3.2): nós na escala de θ e pesos proporcionais
 * à densidade da priori N(0,1) do grupo de referência, normalizados para somar 1.
 *
 * Padrão do ENEM: <b>40 pontos</b> igualmente espaçados (estilo Bock-Mislevy, quadratura
 * retangular ponderada). A escolha de nós/pesos fica isolada aqui (TRI_REGRAS §3.4).
 */
public final class QuadratureGrid {

    /** Constante 1/√(2π) da densidade da normal padrão. */
    private static final double INV_SQRT_2PI = 1.0 / Math.sqrt(2.0 * Math.PI);

    private final double[] nodes;
    private final double[] weights;

    private QuadratureGrid(double[] nodes, double[] weights) {
        this.nodes = nodes;
        this.weights = weights;
    }

    /** Grade do ENEM: 40 nós igualmente espaçados em [−4, +4] com priori N(0,1) normalizada. */
    public static QuadratureGrid enemDefault() {
        return uniform(40, -4.0, 4.0);
    }

    /** Grade genérica: {@code points} nós uniformes em [min, max], pesos = φ(x) normalizados. */
    public static QuadratureGrid uniform(int points, double min, double max) {
        if (points < 2) {
            throw new IllegalArgumentException("A grade precisa de ao menos 2 pontos");
        }
        double[] nodes = new double[points];
        double[] weights = new double[points];
        double step = (max - min) / (points - 1);

        double sum = 0.0;
        for (int q = 0; q < points; q++) {
            double x = min + q * step;
            nodes[q] = x;
            weights[q] = standardNormalDensity(x);
            sum += weights[q];
        }
        for (int q = 0; q < points; q++) {
            weights[q] /= sum; // normaliza para somar 1
        }
        return new QuadratureGrid(nodes, weights);
    }

    /** Densidade da normal padrão N(0,1): φ(x) = e^(−x²/2)/√(2π). */
    private static double standardNormalDensity(double x) {
        return INV_SQRT_2PI * Math.exp(-0.5 * x * x);
    }

    public int size() {
        return nodes.length;
    }

    public double node(int q) {
        return nodes[q];
    }

    public double weight(int q) {
        return weights[q];
    }
}
