package com.platform.modules.exams.dto;

import com.platform.shared.service.UnlockedAchievement;

import java.util.List;

public record FinishAttemptResponse(
    String attemptId,
    String status,
    ScoreDto score,
    List<SubjectPerformance> subjectPerformance,
    int avgTimePerQuestionSeconds,
    int totalTimeSeconds,
    int xpEarned,
    List<UnlockedAchievement> unlockedAchievements,
    TriResult triResult,
    /**
     * true quando a nota foi ofuscada por causa do plano (Free revendo a nota depois, via
     * {@code GET /attempts/{id}/result}) — os campos de nota vêm zerados/vazios de propósito.
     * No encerramento (finish) isso nunca acontece: o aluno acabou de fazer a prova e já viu a
     * tela de resultado (borrada no cliente); o bloqueio real é contra reconsultar depois.
     */
    boolean locked
) {
    /**
     * Nota por TRI (quando há itens calibrados na prova). {@code applied=false} → caiu no
     * fallback da estimativa por dificuldade. Uma nota por área (escala própria por área).
     */
    public record TriResult(
        boolean applied,
        List<TriAreaScore> areas
    ) {}

    public record TriAreaScore(
        String area,
        double score,        // nota na escala ENEM: equalizada quando há coeficientes; senão 100·θ+500 (métrica interna)
        double theta,        // proficiência (escala 0,1)
        double psd,          // precisão (desvio-padrão a posteriori)
        int itemsUsed,       // itens que entraram no cálculo
        int totalItems,      // itens da área na prova
        boolean lowPrecision,// poucos itens → estimativa de baixa precisão
        String source,       // CALIBRATED | SYNTHETIC | MIXED (procedência dos parâmetros)
        boolean equalized    // true → nota linkada à escala oficial do INEP; false → métrica interna (estimativa)
    ) {}
    public record ScoreDto(
        String strategy,
        double percentage,
        int correctAnswers,
        int totalQuestions,
        boolean officialScore,
        Integer estimatedScoreMin,
        Integer estimatedScoreMax,
        String coherence,
        DifficultyBreakdown difficultyBreakdown
    ) {}

    public record DifficultyBreakdown(
        int easyCorrect, int easyTotal,
        int mediumCorrect, int mediumTotal,
        int hardCorrect, int hardTotal
    ) {}

    public record SubjectPerformance(
        String subject,
        int totalQuestions,
        int correctAnswers,
        double percentage
    ) {}
}
