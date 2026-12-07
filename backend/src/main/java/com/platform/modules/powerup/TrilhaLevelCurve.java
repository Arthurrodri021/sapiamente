package com.platform.modules.powerup;

/**
 * Curva de acertos para subir de nível na Trilha.
 * Começa em 5 acertos (N1→N2) e cresce +1 por nível, com teto de 13 (estabiliza).
 * Mantém o ritmo motivador — nunca exige mais que 13 acertos por nível.
 */
public final class TrilhaLevelCurve {

    public static final int BASE = 5;
    public static final int CAP = 13;

    private TrilhaLevelCurve() {}

    /** Acertos necessários para sair do nível {@code level} (>=1) e chegar ao seguinte. */
    public static int requiredForLevel(int level) {
        if (level < 1) level = 1;
        return Math.min(CAP, BASE + (level - 1));
    }
}
