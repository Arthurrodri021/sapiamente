package com.platform.modules.marathon.dto;

import jakarta.validation.constraints.NotBlank;

/** Resposta do aluno a uma questão da Maratona. */
public record SubmitMarathonAnswerRequest(
    @NotBlank String sessionId,
    @NotBlank String selectedOptionId
) {}
