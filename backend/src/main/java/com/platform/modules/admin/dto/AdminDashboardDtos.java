package com.platform.modules.admin.dto;

import java.math.BigDecimal;
import java.util.List;

/** DTOs do dashboard administrativo (visão operacional + observabilidade). */
public final class AdminDashboardDtos {

    private AdminDashboardDtos() {}

    public record DashboardResponse(Operational operational, SystemMetrics system) {}

    /** KPIs de negócio — todos derivados do banco (dados reais). */
    public record Operational(
        long totalUsers,
        long newUsers7d,
        long newUsers30d,
        long activeUsersToday,
        long totalExams,
        long publishedExams,
        long totalQuestions,
        long attemptsToday,
        long attemptsWeek,
        long totalAttempts,
        long pendingReports,
        long activeCoupons,
        long activeSubscriptions,
        BigDecimal estimatedMonthlyRevenue,
        List<PlanCount> planBreakdown
    ) {}

    public record PlanCount(String planId, String planName, long subscriptions) {}

    /**
     * Observabilidade real lida do Micrometer (http.server.requests, JVM, HikariCP).
     * Séries históricas de 60min, DAU temporal e logs ao vivo exigem Prometheus/Loki (Fase 9):
     * sinalizados por {@code timeSeriesAvailable}/{@code liveLogsAvailable} = false.
     */
    public record SystemMetrics(
        long totalRequests,
        long errorRequests,
        double errorRatePct,
        double avgLatencyMs,
        long status2xx,
        long status3xx,
        long status4xx,
        long status5xx,
        List<EndpointCount> topEndpoints,
        long jvmMemUsedMb,
        long jvmMemMaxMb,
        long uptimeSeconds,
        Integer dbPoolActive,
        Integer dbPoolIdle,
        Integer dbPoolMax,
        List<TimePoint> reqPerMinSeries,
        List<LogLine> recentLogs,
        boolean timeSeriesAvailable,
        boolean liveLogsAvailable
    ) {}

    public record EndpointCount(String uri, long count) {}

    /** Ponto de uma série temporal (epoch em segundos + valor). Origem: Prometheus. */
    public record TimePoint(long epochSeconds, double value) {}

    /** Linha de log recente (timestamp ISO + texto). Origem: Loki. */
    public record LogLine(String time, String message) {}
}
