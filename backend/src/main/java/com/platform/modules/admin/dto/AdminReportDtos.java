package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.List;

/** DTOs da moderação de questões reportadas (somente ADMIN). */
public final class AdminReportDtos {

    private AdminReportDtos() {}

    /** Item agregado da fila de moderação: uma questão + total de denúncias abertas. */
    public record ReportedQuestionResponse(
        String questionId,
        int reports,
        String statement,
        String subject,
        String topReason
    ) {}

    /** Quantidade de denúncias abertas por motivo (quebra exibida no detalhe). */
    public record ReasonCount(
        String reason,   // código (GABARITO, ENUNCIADO, …)
        String label,    // rótulo legível
        long count
    ) {}

    /** Uma denúncia individual (motivo + comentário do aluno) exibida no detalhe. */
    public record ReportEntry(
        String reporter, // nome do aluno (ou "Aluno" quando indisponível)
        String reason,
        String label,
        String comment,
        Instant createdAt
    ) {}

    /** Alternativa para a pré-visualização da questão (visão do aluno + gabarito). */
    public record OptionView(
        String label,
        String text,
        boolean correct,
        String comment
    ) {}

    /** Detalhe de uma questão reportada: denúncias individuais, quebra por motivo e a questão (preview/edição). */
    public record ReportedQuestionDetailResponse(
        String questionId,
        String examId,        // para o link "Corrigir" (abre a revisão da prova)
        String statement,
        String subject,
        String language,
        String questionType,
        int totalReports,
        List<ReasonCount> reasonBreakdown,
        List<ReportEntry> reports,
        List<OptionView> options
    ) {}

    /** Item do histórico de moderação (denúncias já resolvidas). */
    public record ResolvedReportResponse(
        String questionId,
        String statement,
        String subject,
        int reports,
        String topReason,
        String action,        // REVISADO | REMOVIDO
        String resolvedBy,
        Instant resolvedAt
    ) {}

    /** Resolução de uma questão reportada: {@code revisar} (dispensa) ou {@code remover} (exclui). */
    public record ResolveReportRequest(
        @NotBlank @Pattern(regexp = "revisar|remover") String action
    ) {}
}
