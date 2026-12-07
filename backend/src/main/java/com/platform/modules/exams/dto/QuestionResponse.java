package com.platform.modules.exams.dto;

import java.util.List;

public record QuestionResponse(
    String questionId,
    int number,
    String statement,
    String subject,
    String difficulty,
    String questionType,
    List<OptionResponse> options
) {
    public record OptionResponse(
        String id,
        String label,
        String text,
        int position,
        boolean isCorrect,
        String comment
    ) {}
}
