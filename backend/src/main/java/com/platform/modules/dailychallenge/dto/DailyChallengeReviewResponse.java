package com.platform.modules.dailychallenge.dto;

import java.util.List;

/**
 * Revisão do desafio do dia (após concluir): cada questão com o gabarito, a alternativa marcada pelo
 * usuário e a explicação (comment) de cada alternativa. Só é retornada para quem já concluiu hoje.
 */
public record DailyChallengeReviewResponse(List<Item> questions) {

    public record Item(
        String id,
        String statement,
        String subject,
        String difficulty,
        String origin,
        String selectedOptionId,
        boolean correct,
        List<Option> options
    ) {}

    public record Option(
        String id,
        String label,
        String text,
        boolean correct,
        boolean selected,
        String comment
    ) {}
}
