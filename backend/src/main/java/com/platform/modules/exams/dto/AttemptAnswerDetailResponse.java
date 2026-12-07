package com.platform.modules.exams.dto;

import java.util.List;

public record AttemptAnswerDetailResponse(
    int questionNumber,
    String selectedOptionId,
    List<String> selectedOptionIds,
    boolean isCorrect,
    String correctOptionId
) {}
