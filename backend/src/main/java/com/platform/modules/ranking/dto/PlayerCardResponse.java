package com.platform.modules.ranking.dto;

import java.util.List;

/** Cartão de jogador (hover no ranking): nome, avatar, em quais rankings está e conquistas. */
public record PlayerCardResponse(
    String userId,
    String name,
    boolean hasAvatar,
    List<RankRow> rankings,
    List<Ach> achievements
) {
    public record RankRow(String board, String label, int rank, long score) {}

    public record Ach(String code, String name, String icon) {}
}
