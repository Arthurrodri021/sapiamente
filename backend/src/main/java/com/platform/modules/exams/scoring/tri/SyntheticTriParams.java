package com.platform.modules.exams.scoring.tri;

/**
 * Parâmetros TRI <b>sintéticos</b> (não calibrados) derivados da dificuldade da questão — usados
 * como fallback quando não há parâmetros reais (CSV do INEP) para uma prova ENEM.
 *
 * <p>Preserva o ESPÍRITO da TRI (a nota depende de QUAIS itens foram acertados, com coerência por
 * dificuldade), mas NÃO reproduz a nota oficial: {@code b} vem de faixas (fácil/médio/difícil),
 * não da régua real calibrada. Sempre rotular como estimativa não-calibrada (source=SYNTHETIC).
 *
 * Mapa: b = EASY −1,0 / MEDIUM 0,0 / HARD +1,0; a = 1,0 (discriminação neutra);
 * c = 0,2 (chute em 5 alternativas); D = 1,0 (mesma métrica dos parâmetros calibrados do INEP).
 */
public final class SyntheticTriParams {

    public static final double A = 1.0;
    public static final double C = 0.2;
    /**
     * Constante de escala do 3PL. <b>1.0</b> — os {@code NU_PARAM} publicados nos microdados do INEP
     * estão nesta métrica (validado empiricamente: r(D=1.0) ≈ 0,998 vs r(D=1.7) ≈ 0,982 contra a nota
     * oficial; a chega a ~5, típico de D=1.0). NÃO troque para 1.7: a spec de referência usa 1.7 para
     * os parâmetros que ELA calibra do zero (a∈[0.3,3]), não para os publicados que importamos aqui.
     */
    public static final double D = 1.0;
    public static final double B_EASY = -1.0;
    public static final double B_MEDIUM = 0.0;
    public static final double B_HARD = 1.0;

    private SyntheticTriParams() {}

    /** Dificuldade da questão → b. EASY/Fácil, HARD/Difícil; demais (médio/nulo) → 0. */
    public static double difficultyToB(String difficulty) {
        String d = difficulty == null ? "" : difficulty.trim().toUpperCase();
        if (d.startsWith("EASY") || d.startsWith("F")) return B_EASY;
        if (d.startsWith("HARD") || d.startsWith("D")) return B_HARD;
        return B_MEDIUM;
    }

    /** TriItem sintético (CALIBRATED, para entrar no EAP) a partir da dificuldade da questão. */
    public static TriItem item(String questionId, String difficulty, boolean correct) {
        return new TriItem(questionId, A, difficultyToB(difficulty), C, ItemStatus.CALIBRATED, correct);
    }
}
