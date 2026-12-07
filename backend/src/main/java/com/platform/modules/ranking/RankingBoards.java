package com.platform.modules.ranking;

/** Nomes dos boards de ranking (uma dinâmica = um board). Centraliza para evitar strings mágicas. */
public final class RankingBoards {

    public static final String DAILY_CHALLENGE = "DAILY_CHALLENGE"; // Dinâmica 1
    public static final String SURVIVAL = "SURVIVAL";               // Dinâmica 3
    public static final String MARATHON = "MARATHON";               // Dinâmica 2
    public static final String LEAGUE_XP = "LEAGUE_XP";             // Ligas semanais: XP acumulado na semana

    private RankingBoards() {}
}
