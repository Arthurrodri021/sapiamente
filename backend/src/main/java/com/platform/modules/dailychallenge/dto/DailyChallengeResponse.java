package com.platform.modules.dailychallenge.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Estado do desafio do dia. {@code status}:
 * <ul>
 *   <li>{@code AVAILABLE} — ainda não jogou hoje (consulta com {@code deferStart}); sem questões
 *       e sem relógio — o cliente chama {@code POST /start} ao jogar;</li>
 *   <li>{@code IN_PROGRESS} — traz as {@code questions} (sem gabarito) para responder;</li>
 *   <li>{@code FINISHED} — traz o {@code result} (já respondeu hoje);</li>
 *   <li>{@code NO_QUESTIONS} — sem questões publicadas para montar o bloco.</li>
 * </ul>
 */
public record DailyChallengeResponse(
    LocalDate date,
    String status,
    List<QuestionItem> questions,
    Result result
) {
    public record QuestionItem(String id, String statement, String subject, String difficulty,
                               String origin, List<Option> options) {}

    public record Option(String id, String label, String text) {}

    public record Result(int correctCount, int total, long timeMs, long score, int rank) {}
}
