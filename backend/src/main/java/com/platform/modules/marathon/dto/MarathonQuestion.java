package com.platform.modules.marathon.dto;

import java.util.List;

/** Questão da Maratona servida ao aluno — sem gabarito (correção é server-side). */
public record MarathonQuestion(
    String id,
    String statement,
    String subject,
    String difficulty,
    String origin,
    List<Option> options
) {
    public record Option(String id, String label, String text) {}
}
