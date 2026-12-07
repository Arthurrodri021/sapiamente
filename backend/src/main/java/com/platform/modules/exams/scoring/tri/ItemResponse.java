package com.platform.modules.exams.scoring.tri;

/**
 * Resposta de um candidato a um item <b>calibrado</b>, pronta para o EAP.
 * {@code correct} = acerto (gabarito); branco/anulada pelo candidato já vem como {@code false}
 * (corrigido como erro — TRI_REGRAS §5).
 */
public record ItemResponse(double a, double b, double c, boolean correct) {}
