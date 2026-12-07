package com.platform.modules.admin;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Progresso REAL de importação de prova, mantido em memória por {@code jobId} (gerado no cliente).
 *
 * O upload é síncrono: enquanto o POST processa as questões/imagens, o cliente consulta
 * {@code GET /api/admin/provas/progress/{jobId}} numa requisição paralela e lê estes contadores.
 * Como o registro é em memória (não passa pelo banco), a leitura enxerga o andamento mesmo com a
 * transação do upload ainda aberta. Entradas antigas são varridas por TTL para não vazar memória.
 */
@Component
public class ImportProgressRegistry {

    /** phase: {@code "questions"} | {@code "images"} | {@code "done"}. */
    public record Progress(String phase, int current, int total, boolean done, long updatedAt) {}

    private static final long TTL_MS = 10 * 60 * 1000L; // 10 min
    private final Map<String, Progress> byJob = new ConcurrentHashMap<>();

    /** Inicia (ou reinicia) uma fase com o total conhecido e contador zerado. */
    public void start(String jobId, String phase, int total) {
        set(jobId, phase, 0, total, false);
    }

    /** Atualiza o contador atual de uma fase. */
    public void advance(String jobId, String phase, int current, int total) {
        set(jobId, phase, current, total, false);
    }

    /** Marca o job como concluído (contador = total). */
    public void finish(String jobId) {
        if (jobId == null || jobId.isBlank()) return;
        Progress p = byJob.get(jobId);
        int total = p != null ? p.total() : 0;
        set(jobId, "done", total, total, true);
    }

    public Progress get(String jobId) {
        return jobId == null ? null : byJob.get(jobId);
    }

    public void clear(String jobId) {
        if (jobId != null) byJob.remove(jobId);
    }

    private void set(String jobId, String phase, int current, int total, boolean done) {
        if (jobId == null || jobId.isBlank()) return;
        sweep();
        byJob.put(jobId, new Progress(phase, current, total, done, System.currentTimeMillis()));
    }

    private void sweep() {
        long now = System.currentTimeMillis();
        byJob.entrySet().removeIf(e -> now - e.getValue().updatedAt() > TTL_MS);
    }
}
