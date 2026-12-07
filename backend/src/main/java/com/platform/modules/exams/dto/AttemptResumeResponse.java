package com.platform.modules.exams.dto;

/** Estado para (re)abrir um simulado: tempo restante autoritativo + metadados. */
public record AttemptResumeResponse(
    String attemptId,
    String examTitle,
    int totalQuestions,
    int durationMinutes,
    int timeRemainingSeconds,
    String status
) {}
