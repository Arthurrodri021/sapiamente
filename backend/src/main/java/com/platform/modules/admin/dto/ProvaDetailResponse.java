package com.platform.modules.admin.dto;

import java.util.List;
import java.util.Set;

/**
 * Detalhe de uma prova para revisão pelo admin (GET /api/admin/provas/{provaId}).
 * Inclui o gabarito (campo {@code correct}) — diferente da visão do aluno.
 */
public record ProvaDetailResponse(
    String provaId,
    String examCode,
    String name,
    String examType,
    Integer year,
    Integer examDay,
    Integer durationMinutes,
    String status,
    boolean hasLanguageSelection,
    Set<String> tags,
    List<Question> questions
) {

    public record Question(
        String id,
        String code,
        String sourceQuestionCode,
        String coItem,
        String statement,
        String difficulty,
        String subject,
        String language,
        String questionType,
        String optionText,
        List<Answer> answers,
        Set<String> tags,
        String internalNote,
        List<MetaEntryDto> metadata,
        String origin,
        Integer examYear,
        String examType
    ) {}

    public record Answer(
        String id,
        String label,
        String text,
        boolean correct,
        int position,
        String comment
    ) {}
}
