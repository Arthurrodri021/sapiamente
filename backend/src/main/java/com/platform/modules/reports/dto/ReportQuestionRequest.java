package com.platform.modules.reports.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Denúncia de questão enviada pelo aluno. {@code reason} é um código conhecido
 * (GABARITO, ENUNCIADO, IMAGEM, ALTERNATIVAS, OUTRO); o service normaliza desconhecidos
 * para OUTRO. {@code comment} é livre e opcional.
 */
public record ReportQuestionRequest(
    @NotBlank @Size(max = 40) String reason,
    @Size(max = 500) String comment
) {}
