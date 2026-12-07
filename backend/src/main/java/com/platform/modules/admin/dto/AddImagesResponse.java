package com.platform.modules.admin.dto;

import java.util.List;

/**
 * Resposta do envio avulso de imagens de questão (POST /api/admin/provas/{id}/images).
 * stored = quantas imagens foram gravadas no R2; warnings = imagens ignoradas e o motivo.
 */
public record AddImagesResponse(int stored, List<String> warnings) {}
