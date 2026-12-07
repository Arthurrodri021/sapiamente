package com.platform.modules.survival.dto;

import jakarta.validation.constraints.NotBlank;

/** Resposta do aluno a uma questão da Morte Súbita. */
public record SubmitSurvivalAnswerRequest(
    @NotBlank String runId,
    @NotBlank String selectedOptionId
) {}
