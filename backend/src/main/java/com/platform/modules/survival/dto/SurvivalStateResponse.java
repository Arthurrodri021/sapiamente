package com.platform.modules.survival.dto;

/**
 * Estado de uma rodada em andamento: identificador da rodada, ofensiva atual e a questão pendente.
 * Retornado ao iniciar (ou retomar) a rodada.
 */
public record SurvivalStateResponse(
    String runId,
    int streak,
    SurvivalQuestion question
) {}
