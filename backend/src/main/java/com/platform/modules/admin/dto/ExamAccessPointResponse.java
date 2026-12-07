package com.platform.modules.admin.dto;

/** Ponto da série de acessos por dia de uma prova (GET /api/admin/metrics/exams/{id}/access). */
public record ExamAccessPointResponse(
    String date,   // ISO yyyy-MM-dd (fuso America/Sao_Paulo)
    long count     // tentativas iniciadas naquele dia
) {}
