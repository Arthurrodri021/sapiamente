package com.platform.modules.exams.scoring.tri;

/**
 * Modelo logístico de 3 parâmetros (ML3 / 3PL) — a Curva Característica do Item (CCI) do ENEM.
 *
 * <pre>
 *   P_i(θ) = c + (1 - c) · 1 / (1 + e^( −D·a·(θ − b) ))
 * </pre>
 *
 * {@code a} = discriminação (&gt;0), {@code b} = dificuldade, {@code c} = acerto casual [0,1),
 * {@code D} = constante de escala (1,0 ou 1,702 — deve ser a MESMA da calibração; ver TRI_REGRAS §1).
 */
public final class ThreeParamLogistic {

    private ThreeParamLogistic() {}

    /** Probabilidade de acerto do item (a,b,c) por um candidato de proficiência θ, com escala D. */
    public static double probability(double theta, double a, double b, double c, double d) {
        double z = -d * a * (theta - b);
        double logistic = 1.0 / (1.0 + Math.exp(z));
        return c + (1.0 - c) * logistic;
    }
}
