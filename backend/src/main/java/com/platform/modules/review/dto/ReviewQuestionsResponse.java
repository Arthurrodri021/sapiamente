package com.platform.modules.review.dto;

import java.util.List;

/** Questões vencidas para revisar — SEM gabarito (não revela a correta durante a resposta). */
public record ReviewQuestionsResponse(List<Item> items) {

    public record Item(
        String questionId,
        String statement,
        String subject,
        String difficulty,
        String origin,
        String questionType,
        List<Option> options
    ) {}

    public record Option(String id, String label, String text) {}
}
