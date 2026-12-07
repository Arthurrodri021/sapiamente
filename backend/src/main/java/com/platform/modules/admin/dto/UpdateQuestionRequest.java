package com.platform.modules.admin.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/** Edição de uma questão durante a revisão (PUT /api/admin/provas/{provaId}/questions/{questionId}). */
public record UpdateQuestionRequest(
    String statement,

    @Pattern(regexp = "EASY|MEDIUM|HARD", message = "dificuldade deve ser EASY, MEDIUM ou HARD")
    String difficulty,

    String subject,

    @Pattern(regexp = "single|multiple", message = "tipo deve ser single ou multiple")
    String questionType,

    @NotEmpty(message = "a questão precisa de pelo menos uma alternativa")
    @Valid
    List<AnswerInput> answers,

    /** Tags livres da questão (substituem question_tags). Admin-only. */
    List<String> tags,

    /** Observação interna (admin-only). Nunca exibida ao aluno. */
    String internalNote,

    /** Metadados internos chave-valor (admin-only). Nunca exibidos ao aluno. */
    List<MetaEntryDto> metadata
) {

    public record AnswerInput(
        String label,
        @NotNull(message = "texto da alternativa é obrigatório")
        String text,
        boolean correct,
        String comment
    ) {}
}
