package com.platform.modules.avatars;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Épocas do ano com ícones sazonais. Um ícone sazonal só pode ser GANHO enquanto a época está
 * ativa (mês do fuso das configurações); depois de ganho, fica com o aluno para sempre.
 */
public enum AvatarSeason {
    VERAO("Verão", "Disponível em janeiro", 1),
    CARNAVAL("Carnaval", "Disponível em fevereiro", 2),
    PASCOA("Páscoa", "Disponível em março e abril", 3, 4),
    JUNINA("Festa Junina", "Disponível em junho e julho", 6, 7),
    PRIMAVERA("Primavera", "Disponível em setembro", 9),
    HALLOWEEN("Halloween", "Disponível em outubro", 10),
    ENEM("Época de ENEM", "Disponível em novembro", 11),
    NATAL("Natal", "Disponível em dezembro", 12);

    private final String label;
    private final String availability;
    private final Set<Integer> months;

    AvatarSeason(String label, String availability, Integer... months) {
        this.label = label;
        this.availability = availability;
        this.months = Set.of(months);
    }

    public String label() { return label; }

    /** Texto curto de quando dá para ganhar ("Disponível em dezembro"). */
    public String availability() { return availability; }

    public boolean isActiveOn(LocalDate date) {
        return months.contains(date.getMonthValue());
    }

    /** Época ativa na data (no máximo uma — os meses não se sobrepõem). */
    public static Optional<AvatarSeason> activeOn(LocalDate date) {
        return Arrays.stream(values()).filter(s -> s.isActiveOn(date)).findFirst();
    }
}
