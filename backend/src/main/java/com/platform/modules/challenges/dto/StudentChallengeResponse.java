package com.platform.modules.challenges.dto;

import java.time.LocalDate;

/**
 * Uma meta ativa na visão do aluno, com o progresso dele no ciclo vigente.
 * {@code completed} = já bateu a meta neste ciclo (recompensa creditada).
 */
public record StudentChallengeResponse(
    String code,
    String title,
    String description,
    String scope,
    String goalType,
    int goalTarget,
    int progress,
    boolean completed,
    int rewardXp,
    int rewardCoins,
    LocalDate endsAt
) {}
