package com.platform.modules.admin.dto;

import java.time.Instant;
import java.util.List;

/**
 * DTOs da área "Inteligência" do admin: onde os alunos mais erram e por que não viram Premium.
 * Percentuais em 0–100 com 1 casa; {@code null} quando não há base para calcular.
 */
public final class AdminInsightsDtos {

    private AdminInsightsDtos() {}

    // ─── Onde os alunos mais erram ──────────────────────────────────────────────

    public record DifficultyInsightsResponse(
        /** Frases curtas com as principais descobertas, já em linguagem de decisão. */
        List<String> findings,
        DifficultySummary summary,
        List<SubjectStat> subjects,
        List<QuestionStat> hardestQuestions,
        /** Questões cuja dificuldade cadastrada não bate com o acerto real. */
        List<QuestionStat> miscalibrated,
        /** Famílias de prova com respostas (para o filtro). */
        List<String> examTypes,
        int minAnswers,
        /** Saídas do simulado sem finalizar (eventos de navegação; só de quem aceitou a medição). */
        SimuladoExits exits
    ) {}

    public record SimuladoExits(long exits, long pauses, long leaves, Double avgAnswered, Double avgProgressPct) {}

    public record DifficultySummary(
        long answers,
        long students,
        long questions,
        Double accuracyPct,
        /** Tempo médio por questão no simulado (a Trilha não mede tempo). */
        Double avgTimeSeconds
    ) {}

    public record SubjectStat(
        String subject,
        /** LINGUAGENS | HUMANAS | EXATAS | null. */
        String area,
        long answers,
        long students,
        Double accuracyPct,
        Double easyPct,
        Double mediumPct,
        Double hardPct,
        /** Tempo médio (s) nas respostas certas e erradas do simulado. */
        Double avgTimeCorrect,
        Double avgTimeWrong,
        /** % dos erros no simulado respondidos em menos de {@code FAST_SECONDS} — sinal de chute. */
        Double fastWrongPct
    ) {}

    public record QuestionStat(
        String questionId,
        String examId,
        String questionCode,
        String examName,
        String subject,
        /** Dificuldade cadastrada: EASY | MEDIUM | HARD. */
        String difficulty,
        long answers,
        Double accuracyPct,
        Double avgTimeSeconds,
        /** Começo do enunciado, sem marcação. */
        String snippet,
        String correctLabel,
        /** Alternativa errada mais marcada e a fatia das respostas que ela levou. */
        String topWrongLabel,
        Double topWrongPct,
        List<OptionStat> options,
        /** Só em "miscalibrated": HARDER (mais difícil que o cadastrado) | EASIER. */
        String calibration
    ) {}

    public record OptionStat(String label, boolean correct, long count, Double pct) {}

    // ─── Por que não viram Premium ──────────────────────────────────────────────

    public record ConversionInsightsResponse(
        List<String> findings,
        ConversionSummary summary,
        List<FunnelStep> funnel,
        List<ComparisonRow> comparison,
        List<FrictionRow> friction,
        List<SegmentRow> byOrigin,
        List<SegmentRow> byPlatform,
        List<SegmentRow> bySection,
        List<EngagedFreeUser> engagedFree,
        /** Período do recorte (dias de cadastro); 0 = todos. */
        int days,
        /** Camada 2: o que os eventos de navegação mostram no mesmo período. */
        EventsInsight events
    ) {}

    /**
     * Eventos de navegação (só de quem aceitou os cookies de medição). "Pessoas" = conta, ou o navegador
     * de um visitante (ligado à conta se ele se cadastrar depois).
     */
    public record EventsInsight(
        /** Primeiro evento já gravado (null = coleta ainda sem dados). */
        Instant collectingSince,
        long trackedUsers,
        long trackedVisitors,
        /** Viu um limite → abriu os planos → começou a assinar → assinou. */
        List<FunnelStep> purchaseFunnel,
        long coinCheckouts,
        List<PlanSourceRow> planSources,
        List<PaywallRow> paywalls
    ) {}

    public record PlanSourceRow(String source, String label, long viewers, long checkouts, long paid,
                                Double checkoutPct, Double paidPct) {}

    public record PaywallRow(String reason, String label, long shown, long openedPlans, long startedCheckout,
                             Double openedPct, Double checkoutPct) {}

    public record ConversionSummary(
        long users,
        /** Já pagaram ao menos uma vez (cortesia do admin não conta). */
        long payers,
        long payingNow,
        Double conversionPct,
        /** Mediana de dias entre o cadastro e o primeiro pagamento. */
        Double medianDaysToConvert,
        /** Pagantes cuja assinatura mais recente foi cancelada ou expirou. */
        long churned,
        /** Premium por cortesia do admin (fora da conversão). */
        long courtesy
    ) {}

    public record FunnelStep(String key, String label, long users, Double pctOfUsers, Double dropFromPrevious) {}

    /** Mesmo indicador para quem virou Premium e quem não virou. */
    public record ComparisonRow(String label, Double payers, Double nonPayers, String unit) {}

    /** Sinal de "bateu no limite do Free": quantos sentiram e quanto cada grupo converte. */
    public record FrictionRow(String key, String label, long users, Double pctOfUsers, Double conversionPct) {}

    public record SegmentRow(String label, long users, long payers, Double conversionPct) {}

    public record EngagedFreeUser(
        String userId,
        String name,
        String email,
        long answers30d,
        long activeDays30d,
        Instant lastSeenAt,
        String origin,
        String platform
    ) {}
}
