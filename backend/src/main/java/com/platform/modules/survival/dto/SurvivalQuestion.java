package com.platform.modules.survival.dto;

import java.util.List;

/** Questão da Morte Súbita servida ao aluno — sem gabarito (correção é server-side). */
public record SurvivalQuestion(
    String id,
    String statement,
    String subject,
    String difficulty,
    String origin,
    List<Option> options
) {
    public record Option(String id, String label, String text) {}
}
