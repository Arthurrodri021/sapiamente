package com.platform.modules.exams.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Corpo (opcional) de POST /api/exams/{examId}/attempts.
 * {@code language} = língua estrangeira escolhida (en|es) em provas com seleção de língua.
 * {@code adReward} = o aluno Free assistiu ao anúncio Premiado para começar sem gastar moedas (app).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StartAttemptRequest(
    String language,
    Boolean adReward
) {}
