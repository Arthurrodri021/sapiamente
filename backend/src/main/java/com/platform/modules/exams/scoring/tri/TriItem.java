package com.platform.modules.exams.scoring.tri;

/**
 * Item da prova com a resposta do candidato, antes de filtrar para o cálculo.
 * Carrega o status e os parâmetros (que podem estar ausentes). Só itens {@link #usable()}
 * entram no EAP (TRI_REGRAS §2.2).
 *
 * @param correct acerto do candidato; branco/anulada pelo candidato = {@code false} (TRI_REGRAS §5)
 */
public record TriItem(String id, Double a, Double b, Double c, ItemStatus status, boolean correct) {

    /** Item utilizável no cálculo: CALIBRADO com a,b,c válidos (a&gt;0, 0≤c&lt;1). */
    public boolean usable() {
        return status == ItemStatus.CALIBRATED
            && a != null && b != null && c != null
            && a > 0 && c >= 0 && c < 1;
    }
}
