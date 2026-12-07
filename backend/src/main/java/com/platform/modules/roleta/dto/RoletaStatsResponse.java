package com.platform.modules.roleta.dto;

import java.util.List;

/** Evolução de desempenho na Roleta (#9): totais, acurácia por dia e desempenho por área. */
public record RoletaStatsResponse(
    int totalSessions,
    int totalAnswered,
    int totalCorrect,
    double accuracyPercent,
    int totalXp,
    int totalCoins,
    int bestStreak,
    List<DayStat> accuracyByDay,
    List<AreaStat> byArea
) {
    /** Acurácia agregada de um dia (uma bolinha na linha do tempo). */
    public record DayStat(String date, int answered, int correct, double accuracyPercent) {}

    /** Desempenho numa área (LINGUAGENS | HUMANAS | EXATAS | OUTROS). */
    public record AreaStat(String area, int answered, int correct, double accuracyPercent) {}
}
