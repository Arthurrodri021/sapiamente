package com.platform.modules.roleta.dto;

/** Resposta de um visitante (sem login) na roleta guest — validada no servidor. */
public record PublicAnswerRequest(
    String questionId,
    String selectedOptionId
) {}
