package com.platform.modules.league;

/**
 * Divisões das Ligas semanais, em ordem crescente (ordinal = índice do tier).
 * Bronze é a base (não rebaixa); Diamante é o topo (não promove).
 */
public enum LeagueTier {
    BRONZE("Bronze", "🥉"),
    PRATA("Prata", "🥈"),
    OURO("Ouro", "🥇"),
    SAFIRA("Safira", "🔷"),
    RUBI("Rubi", "♦️"),
    DIAMANTE("Diamante", "💎");

    private final String displayName;
    private final String emoji;

    LeagueTier(String displayName, String emoji) {
        this.displayName = displayName;
        this.emoji = emoji;
    }

    public String displayName() { return displayName; }
    public String emoji() { return emoji; }
    public int index() { return ordinal(); }

    public static int count() { return values().length; }

    /** Tier pelo índice, com clamp defensivo em [0, último]. */
    public static LeagueTier fromIndex(int i) {
        int clamped = Math.max(0, Math.min(i, values().length - 1));
        return values()[clamped];
    }

    public boolean isTop() { return ordinal() == values().length - 1; }
    public boolean isBottom() { return ordinal() == 0; }

    public LeagueTier promoted() { return isTop() ? this : values()[ordinal() + 1]; }
    public LeagueTier relegated() { return isBottom() ? this : values()[ordinal() - 1]; }
}
