package com.platform.modules.roleta.dto;

/** Resultado da validação de uma resposta guest: acerto e a alternativa correta (para feedback). */
public record PublicAnswerResponse(
    boolean correct,
    String correctOptionId
) {}
