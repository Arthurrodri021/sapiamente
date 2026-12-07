package com.platform.modules.exams.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;

/**
 * Envio de resposta. Para escolha única, envie {@code selectedOptionId} (compatível
 * com clientes existentes). Para múltipla escolha, envie {@code selectedOptionIds}.
 * Ao menos um dos dois deve estar presente (validado no serviço).
 */
public record SubmitAnswerRequest(
    @NotNull String questionId,
    String selectedOptionId,
    List<String> selectedOptionIds,
    @PositiveOrZero int timeSpentSeconds
) {}
