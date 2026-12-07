package com.platform.modules.league.dto;

import java.util.List;

/**
 * Estado da liga do usuário na semana atual: sua divisão, o placar geral da semana (todos os
 * jogadores, agrupados por divisão, com zonas de promoção/rebaixamento calculadas na sala de cada
 * um) e o desfecho do último fechamento (banner).
 */
public record LeagueResponse(
    String tier,          // nome do enum (BRONZE..DIAMANTE)
    String tierName,      // rótulo exibível (Bronze..Diamante)
    String tierEmoji,
    int tierIndex,
    int totalTiers,
    String cycle,         // semana ISO atual (AAAA-Www)
    int promoteCount,     // quantos sobem (0 no topo)
    int relegateCount,    // quantos descem (0 na base)
    int myRank,           // posição do usuário (1-based) na SALA dele (é o que decide sobe/desce)
    long myXp,            // XP do usuário nesta semana
    String lastResult,    // PROMOTED | RELEGATED do último fechamento (null se nada a mostrar)
    List<Entry> entries
) {
    public record Entry(
        int rank,           // posição (1-based) dentro da divisão do jogador
        String userId,
        String name,
        boolean hasAvatar,
        long xp,
        boolean isMe,
        String zone,        // PROMOTION | RELEGATION | SAFE (na sala do jogador)
        int tierIndex,      // divisão do jogador (0 = Bronze .. 5 = Diamante)
        String tierName,
        String tierEmoji
    ) {}
}
