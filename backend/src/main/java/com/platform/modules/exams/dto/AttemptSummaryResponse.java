package com.platform.modules.exams.dto;

public record AttemptSummaryResponse(
    String id,
    String examId,
    String examTitle,
    String status,
    int totalQuestions,
    int answeredQuestions,
    int correctAnswers,
    double percentage,
    String startedAt,
    String finishedAt,
    Integer timeRemainingSeconds,
    /** true quando correctAnswers/percentage vêm zerados por ofuscação (plano Free, concluída). */
    boolean locked
) {}
