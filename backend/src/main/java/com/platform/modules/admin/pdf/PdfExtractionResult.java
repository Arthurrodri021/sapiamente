package com.platform.modules.admin.pdf;

import com.platform.modules.admin.dto.ImportExamRequest;

import java.util.List;

/**
 * Resultado da extração mecânica de um PDF (LeitorPdf — Fase 1).
 *
 * @param request rascunho de importação (mesmo schema do JSON), pronto para o pipeline de persistência
 * @param images  imagens embutidas extraídas do PDF (já em PNG), a serem gravadas no R2
 * @param warnings avisos de qualidade (questão sem alternativas, possível fórmula, imagens a associar…)
 */
public record PdfExtractionResult(
    ImportExamRequest request,
    List<ExtractedImage> images,
    List<String> warnings
) {}
