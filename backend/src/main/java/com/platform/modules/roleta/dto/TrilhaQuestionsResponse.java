package com.platform.modules.roleta.dto;

import java.util.List;

public record TrilhaQuestionsResponse(
    String trilhaId,
    List<RoletaQuestionItem> questions
) {
    public record RoletaQuestionItem(
        String id,
        String statement,
        String subject,
        String difficulty,
        /** Origem da questão (ex.: "ENEM 2023") — selo de procedência no palco. */
        String origin,
        List<OptionItem> options
    ) {}

    public record OptionItem(
        String id,
        String label,
        String text
    ) {}
}
