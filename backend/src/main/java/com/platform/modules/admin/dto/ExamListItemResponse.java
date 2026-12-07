package com.platform.modules.admin.dto;

/**
 * Item da listagem de TODAS as provas do sistema para edição (GET /api/admin/provas/exams).
 * Diferente de {@link ProvaListItemResponse} (que lista uploads): aqui vêm todas as provas
 * de {@code exams}, inclusive as seedadas que nunca passaram por upload.
 */
public record ExamListItemResponse(
    String provaId,
    String examCode,
    String name,
    String examType,
    Integer year,
    String status,
    long questionsCount
) {}
