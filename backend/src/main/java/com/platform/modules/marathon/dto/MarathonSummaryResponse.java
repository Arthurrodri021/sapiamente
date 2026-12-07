package com.platform.modules.marathon.dto;

/** Resumo ao encerrar a sessão: total desta rodada e a posição do usuário no ranking do ciclo. */
public record MarathonSummaryResponse(
    long sessionPoints,
    int totalCorrect,
    int totalAnswered,
    Integer rank
) {}
