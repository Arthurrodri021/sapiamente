package com.platform.modules.review.dto;

import java.util.List;

/** Resposta do aluno numa questão da revisão. Aceita única (compat) ou múltipla (conjunto). */
public record SubmitReviewAnswerRequest(
    String selectedOptionId,
    List<String> selectedOptionIds
) {}
