package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** DTOs da administração das roletas curadas (tela "Roleta"). */
public final class AdminRoletaDtos {

    private AdminRoletaDtos() {}

    /** Roleta para a tabela. {@code managed}=false são as trilhas por disciplina (automáticas, só leitura). */
    public record RoletaTrilhaResponse(
        String id,
        String name,
        String emoji,
        String description,
        String area,
        String planGate,        // FREE | PREMIUM
        String selectionMode,   // TAGS | QUESTIONS | SUBJECT
        boolean active,
        int position,
        List<String> tags,
        List<QuestionRef> questions,
        long questionCount,
        boolean managed,
        /** Só p/ trilhas por disciplina: true = já tem override salvo (pode ser restaurada). */
        boolean overridden
    ) {}

    /** Customização de uma trilha por disciplina (nome/emoji/descrição/gate). */
    public record UpsertSubjectOverrideRequest(
        @NotBlank String subject,
        @Size(max = 120) String name,
        @Size(max = 16) String emoji,
        @Size(max = 400) String description,
        @NotNull @Pattern(regexp = "FREE|PREMIUM", message = "planGate deve ser FREE ou PREMIUM") String planGate
    ) {}

    /** Referência enxuta de uma questão escolhida (modo QUESTIONS). */
    public record QuestionRef(
        String id,
        String code,
        String subject,
        String difficulty,
        String statementPreview
    ) {}

    public record CreateRoletaTrilhaRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 16) String emoji,
        @Size(max = 400) String description,
        String area,
        @NotNull @Pattern(regexp = "FREE|PREMIUM", message = "planGate deve ser FREE ou PREMIUM") String planGate,
        @NotNull @Pattern(regexp = "TAGS|QUESTIONS", message = "selectionMode deve ser TAGS ou QUESTIONS") String selectionMode,
        List<String> tags,
        List<String> questionIds,
        Boolean active
    ) {}

    public record UpdateRoletaTrilhaRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 16) String emoji,
        @Size(max = 400) String description,
        String area,
        @NotNull @Pattern(regexp = "FREE|PREMIUM", message = "planGate deve ser FREE ou PREMIUM") String planGate,
        @NotNull @Pattern(regexp = "TAGS|QUESTIONS", message = "selectionMode deve ser TAGS ou QUESTIONS") String selectionMode,
        List<String> tags,
        List<String> questionIds,
        Boolean active,
        Integer position
    ) {}

    /** Item do picker de questões (busca por disciplina/tag/trecho). */
    public record RoletaQuestionSearchItem(
        String id,
        String code,
        String subject,
        String difficulty,
        List<String> tags,
        String statementPreview
    ) {}

    /** Métrica de jogadas por roleta. */
    public record RoletaMetricsResponse(
        String id,
        String name,
        String planGate,
        boolean active,
        long totalPlays,
        long distinctUsers,
        long finishedPlays,
        Double avgAccuracy
    ) {}
}
