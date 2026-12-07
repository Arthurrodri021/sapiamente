package com.platform.modules.ranking;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.IsoFields;

/** Janela do ranking. A chave do ciclo é derivada da data (fuso das configurações). */
public enum RankingPeriod {
    DAILY,
    WEEKLY,
    MONTHLY;

    /** Chave do ciclo para a data: dia {@code 2026-07-16}, semana ISO {@code 2026-W29}, mês {@code 2026-07}. */
    public String cycleKey(LocalDate date) {
        return switch (this) {
            case DAILY -> date.toString();
            case WEEKLY -> date.get(IsoFields.WEEK_BASED_YEAR)
                + "-W" + String.format("%02d", date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            case MONTHLY -> YearMonth.from(date).toString();
        };
    }
}
