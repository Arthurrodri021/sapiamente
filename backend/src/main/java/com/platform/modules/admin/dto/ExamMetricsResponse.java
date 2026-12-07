package com.platform.modules.admin.dto;

/**
 * Métricas de utilização de uma prova (GET /api/admin/metrics/exams).
 *
 * @param totalAttempts    tentativas iniciadas (cada início conta como 1 acesso)
 * @param distinctUsers    usuários distintos que acessaram a prova
 * @param finishedAttempts tentativas concluídas (status FINISHED)
 * @param avgPercentage    % média de acerto das concluídas (null se nenhuma)
 */
public record ExamMetricsResponse(
    String provaId,
    String examCode,
    String name,
    String examType,
    String status,
    long totalAttempts,
    long distinctUsers,
    long finishedAttempts,
    Double avgPercentage
) {}
