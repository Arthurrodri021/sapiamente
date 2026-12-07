package com.platform.modules.exams.dto;

public record AttemptStartResponse(
    String attemptId,
    String examId,
    String examTitle,
    String startedAt,
    String status,
    int totalQuestions,
    int durationMinutes
) {}
