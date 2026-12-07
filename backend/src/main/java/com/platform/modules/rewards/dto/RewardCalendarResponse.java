package com.platform.modules.rewards.dto;

import java.util.List;

/**
 * Estado do calendário de recompensas (PD-4) para a tela do aluno.
 * {@code days} é o ciclo de 7 dias (segunda = 1 … domingo = 7: o que cada dia dá);
 * {@code currentDay} é o dia da última coleta (1–7, 0 = nunca coletou); {@code week} é o estado
 * de cada dia da semana atual.
 */
public record RewardCalendarResponse(
    List<RewardDay> days,
    int currentDay,
    /** Dia (1–7) que uma coleta AGORA concederia — destaca a casa atual na tira. */
    int todayDay,
    boolean claimedToday,
    boolean claimableToday,
    int voucherBalance,
    int totalDays,
    /** Dias que faltam para o próximo marco mensal (1–30). */
    int daysToMonthlyGift,
    /** Semana atual (segunda a domingo) com o estado de cada dia. */
    List<WeekDay> week
) {
    /**
     * Um dia do ciclo com o que ele concede. {@code kind}: COINS | AVATAR (ícone novo) | POWERUP |
     * HEART | VOUCHER. {@code coins} = moedas do dia (0 quando o prêmio é ícone/power-up/coração).
     * {@code seasonLabel}: época do ícone sazonal a ganhar (ex.: "Natal"), null se não sazonal.
     */
    public record RewardDay(int day, int coins, int xp, boolean voucherDay, boolean heartDay,
                            String kind, String seasonLabel) {}

    /**
     * Um dia da semana atual. {@code status}: CLAIMED (coletou) · AVAILABLE (hoje, a coletar) ·
     * NOT_CLAIMED (passou: acessou e não coletou) · MISSED (passou: não acessou) · UPCOMING (futuro) ·
     * NONE (antes do cadastro).
     */
    public record WeekDay(int day, String date, String status) {}
}
