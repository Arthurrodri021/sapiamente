package com.platform.modules.admin.dto;

/** Item da lista de uploads de prova (GET /api/admin/provas). */
public record ProvaListItemResponse(
    String uploadId,
    String provaId,
    String fileName,
    String fileType,
    String examName,
    int questions,
    int images,
    String status,
    String uploadedAt
) {}
