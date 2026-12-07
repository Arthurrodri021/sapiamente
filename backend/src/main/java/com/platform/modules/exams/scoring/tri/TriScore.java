package com.platform.modules.exams.scoring.tri;

/**
 * Nota TRI de uma área.
 *
 * @param theta      proficiência estimada (escala 0,1)
 * @param psd        precisão (desvio-padrão a posteriori)
 * @param score      nota na escala do ENEM (100·θ+500), arredondada a 1 casa
 * @param itemsUsed  itens CALIBRADO que entraram no cálculo
 * @param totalItems total de itens da prova (incluindo não-calibrados/anulados)
 */
public record TriScore(double theta, double psd, double score, int itemsUsed, int totalItems) {}
