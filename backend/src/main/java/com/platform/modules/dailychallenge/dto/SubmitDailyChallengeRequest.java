package com.platform.modules.dailychallenge.dto;

import java.util.List;

/** Envio do desafio do dia: a alternativa escolhida em cada questão. */
public record SubmitDailyChallengeRequest(List<Answer> answers) {
    public record Answer(String questionId, String selectedOptionId) {}
}
