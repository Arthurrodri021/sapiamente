package com.platform.modules.ranking.dto;

import java.util.List;

/**
 * Placar de um board/ciclo: o {@code top} (ranqueado) e {@code me} (a linha do usuário atual, mesmo
 * quando fora do top — {@code null} se ele ainda não pontuou).
 */
public record LeaderboardResponse(
    String board,
    String period,
    String cycle,
    List<Entry> top,
    Entry me
) {
    public record Entry(int rank, String userId, String name, boolean hasAvatar, long score, boolean isMe) {}
}
