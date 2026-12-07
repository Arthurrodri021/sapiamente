package com.platform.modules.admin.dto;

import java.util.List;

/**
 * Resposta do upload de prova (handoff-admin.md §5).
 *
 * @param uploadId           id do registro de upload
 * @param provaId            id da prova criada (null se nenhuma prova foi gerada, ex.: PDF)
 * @param questoesDetectadas nº de questões importadas
 * @param imagensDetectadas  nº de imagens recebidas no upload
 * @param status             status resultante (DRAFT | REVIEW_REQUIRED | ERROR)
 * @param avisos             alertas não-fatais do parsing (ex.: questão sem gabarito)
 */
public record ProvaUploadResponse(
    String uploadId,
    String provaId,
    int questoesDetectadas,
    int imagensDetectadas,
    String status,
    List<String> avisos
) {}
