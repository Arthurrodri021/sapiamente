package com.platform.modules.avatars.dto;

import java.util.List;

/**
 * Coleção de ícones do aluno ({@code GET /api/users/me/avatars}).
 * {@code currentSeason}/{@code currentSeasonLabel}: época ativa hoje (null fora de época).
 */
public record AvatarCollectionResponse(
    List<AvatarItem> items,
    int unlockedCount,
    int totalCount,
    String currentSeason,
    String currentSeasonLabel
) {
    /**
     * Um ícone. {@code category}: STARTER | ANIMAL | SEASONAL. {@code howToUnlock}: texto para o
     * ícone bloqueado ("Prêmio diário de quarta-feira", "Natal · disponível em dezembro").
     */
    public record AvatarItem(
        String id,
        String label,
        String category,
        String season,
        String seasonLabel,
        boolean inSeason,
        boolean unlocked,
        String unlockedAt,
        String howToUnlock
    ) {}
}
