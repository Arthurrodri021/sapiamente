package com.platform.modules.review.dto;

import java.util.List;

/** Resultado de responder uma questão da revisão — COM gabarito e comentário (revela). */
public record ReviewAnswerResponse(
    boolean correct,
    String correctOptionId,
    int box,
    boolean mastered,
    List<Option> options
) {
    public record Option(
        String id,
        String label,
        String text,
        boolean correct,
        boolean selected,
        String comment
    ) {}
}
