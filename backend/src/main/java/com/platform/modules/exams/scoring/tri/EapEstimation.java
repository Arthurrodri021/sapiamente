package com.platform.modules.exams.scoring.tri;

/**
 * Resultado da estimação da proficiência por EAP.
 *
 * @param theta     proficiência estimada na escala (0,1) — média da posteriori
 * @param psd       Posterior Standard Deviation (precisão; quanto menor, mais confiável)
 * @param itemsUsed quantos itens CALIBRADO entraram no cálculo
 */
public record EapEstimation(double theta, double psd, int itemsUsed) {}
