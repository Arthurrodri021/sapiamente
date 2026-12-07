package com.platform.modules.exams.scoring.tri;

/**
 * Conversão linear de θ (escala 0,1) para a escala de reporte do ENEM (TRI_REGRAS §4):
 *
 * <pre>nota = mean + sd · θ   (ENEM: mean=500, sd=100)</pre>
 *
 * 500 = média do grupo de referência (concluintes do EM de 2009); 100 = desvio-padrão.
 * Há <b>uma escala por área</b> — notas de áreas diferentes não são comparáveis. A nota NÃO
 * é travada em [0,1000]: os extremos dependem dos itens da prova.
 */
public final class EnemScale {

    public static final double DEFAULT_MEAN = 500.0;
    public static final double DEFAULT_SD = 100.0;

    private final double mean;
    private final double sd;

    public EnemScale(double mean, double sd) {
        this.mean = mean;
        this.sd = sd;
    }

    public static EnemScale enemDefault() {
        return new EnemScale(DEFAULT_MEAN, DEFAULT_SD);
    }

    public double toScore(double theta) {
        return mean + sd * theta;
    }
}
