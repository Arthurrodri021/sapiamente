package com.platform.modules.admin.dto;

import java.util.List;

/** DTOs do import de parâmetros TRI (microdados do INEP) — somente ADMIN. */
public final class AdminTriDtos {

    private AdminTriDtos() {}

    /** Resultado do import: quantos itens casaram com questões e como foram classificados. */
    public record TriImportResponse(
        int totalRows,
        int matched,
        int unmatched,
        int calibrated,
        int annulled,
        int invalid,
        List<String> sampleUnmatched
    ) {}

    /** Resumo do acervo calibrado (badge/estado da tela admin). */
    public record TriSummaryResponse(
        long calibrated,
        long annulled,
        long notCalibrated
    ) {}

    /** Resultado do import dos coeficientes de equalização (CSV pequeno gerado offline). */
    public record EquatingImportResponse(
        String examId,
        int imported,
        List<EquatingRow> areas,
        List<String> warnings
    ) {}

    /** Uma linha de coeficiente de equalização importada (para conferência na resposta). */
    public record EquatingRow(
        String area,
        double slope,
        double intercept,
        Double r,
        Double rmse,
        Integer nSample
    ) {}

    /**
     * Resultado da reclassificação de dificuldade pela TRI (terços por área): itens calibrados
     * considerados, quantos mudaram e a distribuição final por área.
     */
    public record DifficultyRecalcResponse(int calibrated, int changed, List<AreaDifficulty> areas) {
        public record AreaDifficulty(String area, int total, int easy, int medium, int hard) {}
    }
}
