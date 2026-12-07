package com.platform.modules.admin.dto;

/**
 * Progresso REAL de uma importação de prova em andamento (consultado por polling).
 *
 * @param phase   fase atual: {@code "questions"}, {@code "images"}, {@code "done"} ou
 *                {@code "pending"} (job ainda não iniciou / desconhecido).
 * @param current itens já processados na fase.
 * @param total   itens totais da fase (0 = ainda desconhecido → barra indeterminada).
 * @param done    true quando o processamento terminou.
 */
public record ImportProgressResponse(String phase, int current, int total, boolean done) {
    public static ImportProgressResponse pending() {
        return new ImportProgressResponse("pending", 0, 0, false);
    }
}
