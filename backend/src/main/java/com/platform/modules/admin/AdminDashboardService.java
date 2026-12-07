package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminDashboardDtos.*;
import com.platform.modules.admin.observability.LokiQueryClient;
import com.platform.modules.admin.observability.PrometheusQueryClient;
import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.coupons.CouponRepository;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.modules.reports.QuestionReportRepository;
import com.platform.modules.reports.entity.QuestionReport;
import com.platform.shared.repository.UserRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Dados do dashboard administrativo. A parte OPERACIONAL vem do banco (contagens reais); a de
 * OBSERVABILIDADE é lida do Micrometer (http.server.requests, JVM, HikariCP) — sem depender de
 * Prometheus/Loki, que entram na Fase 9 (séries históricas, DAU temporal e logs ao vivo).
 */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private static final ZoneId BR_ZONE = ZoneId.of("America/Sao_Paulo");

    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final ExamAttemptRepository attemptRepository;
    private final QuestionReportRepository reportRepository;
    private final CouponRepository couponRepository;
    private final PlanRepository planRepository;
    private final MeterRegistry meterRegistry;
    private final PrometheusQueryClient prometheus;
    private final LokiQueryClient loki;

    /**
     * Req/min agregado nos últimos 60min (rate por 1m × 60), sem o tráfego interno
     * (scrape do Prometheus em /actuator/*) nem o UNKNOWN (404 de robôs/scanners).
     */
    private static final String Q_REQ_PER_MIN =
        "sum(rate(http_server_requests_seconds_count{uri!~\"/actuator.*|UNKNOWN\"}[1m])) * 60";

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {
        return new DashboardResponse(operational(), system());
    }

    // ── Operacional (banco) ──────────────────────────────────────────────────────

    private Operational operational() {
        Instant now = Instant.now();
        Instant startOfToday = LocalDate.now(BR_ZONE).atStartOfDay(BR_ZONE).toInstant();
        Instant sevenDaysAgo = now.minus(7, ChronoUnit.DAYS);
        Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);

        // Assinaturas ativas: contagem por plano + receita mensal estimada.
        List<Subscription> active = subscriptionRepository.findByStatus("ACTIVE");
        Map<String, Plan> plans = new LinkedHashMap<>();
        planRepository.findAll().forEach(p -> plans.put(p.getId(), p));

        Map<String, Long> byPlan = new LinkedHashMap<>();
        BigDecimal mrr = BigDecimal.ZERO;
        for (Subscription s : active) {
            byPlan.merge(s.getPlanId(), 1L, Long::sum);
            Plan plan = plans.get(s.getPlanId());
            if (plan != null) {
                mrr = mrr.add(monthlyValue(plan));
            }
        }
        List<PlanCount> planBreakdown = byPlan.entrySet().stream()
            .map(e -> new PlanCount(
                e.getKey(),
                plans.containsKey(e.getKey()) ? plans.get(e.getKey()).getName() : e.getKey(),
                e.getValue()))
            .sorted(Comparator.comparingLong(PlanCount::subscriptions).reversed())
            .toList();

        long activeCoupons = couponRepository.findAll().stream()
            .filter(this::isCouponActive)
            .count();

        return new Operational(
            userRepository.count(),
            userRepository.countByCreatedAtAfter(sevenDaysAgo),
            userRepository.countByCreatedAtAfter(thirtyDaysAgo),
            attemptRepository.countDistinctActiveUsersSince(startOfToday),
            examRepository.count(),
            examRepository.countByStatus("PUBLISHED"),
            questionRepository.count(),
            attemptRepository.countByStartedAtAfter(startOfToday),
            attemptRepository.countByStartedAtAfter(sevenDaysAgo),
            attemptRepository.count(),
            reportRepository.countByStatus(QuestionReport.STATUS_OPEN),
            activeCoupons,
            active.size(),
            mrr.setScale(2, RoundingMode.HALF_UP),
            planBreakdown
        );
    }

    /** Valor mensal normalizado: mensal = preço; anual = preço/12; outros (free/NONE) = 0. */
    private BigDecimal monthlyValue(Plan plan) {
        String cycle = plan.getBillingCycle() == null ? "NONE" : plan.getBillingCycle();
        return switch (cycle) {
            case "MONTHLY" -> plan.getPrice();
            case "ANNUAL", "YEARLY" -> plan.getPrice().divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            default -> BigDecimal.ZERO;
        };
    }

    private boolean isCouponActive(Coupon c) {
        return !c.getValidUntil().isBefore(LocalDate.now(BR_ZONE)) && c.getUsedCount() < c.getMaxUses();
    }

    // ── Observabilidade (Micrometer) ─────────────────────────────────────────────

    /**
     * Rotas fora das métricas do painel: /actuator/* (scrape do Prometheus a cada 15s,
     * healthchecks) e UNKNOWN (requisições sem handler — 404 de robôs/scanners), que
     * inflariam o total e a taxa de erro sem refletir uso real.
     */
    static boolean isIgnoredUri(String uri) {
        return uri != null && (uri.startsWith("/actuator") || uri.equals("UNKNOWN"));
    }

    private SystemMetrics system() {
        Collection<Timer> timers = meterRegistry.find("http.server.requests").timers();

        long total = 0;
        double totalTimeMs = 0;
        long s2 = 0, s3 = 0, s4 = 0, s5 = 0;
        Map<String, Long> byUri = new LinkedHashMap<>();

        for (Timer t : timers) {
            String uri = t.getId().getTag("uri");
            if (isIgnoredUri(uri)) continue;

            long count = t.count();
            total += count;
            totalTimeMs += t.totalTime(TimeUnit.MILLISECONDS);

            String status = t.getId().getTag("status");
            if (status != null && !status.isEmpty()) {
                switch (status.charAt(0)) {
                    case '2' -> s2 += count;
                    case '3' -> s3 += count;
                    case '4' -> s4 += count;
                    case '5' -> s5 += count;
                    default -> { /* 1xx ignorado */ }
                }
            }
            if (uri != null && !uri.isBlank()) {
                byUri.merge(uri, count, Long::sum);
            }
        }

        long errors = s4 + s5;
        double errorRate = total > 0 ? round2((double) errors / total * 100) : 0.0;
        double avgLatency = total > 0 ? round2(totalTimeMs / total) : 0.0;

        List<EndpointCount> topEndpoints = byUri.entrySet().stream()
            .map(e -> new EndpointCount(e.getKey(), e.getValue()))
            .sorted(Comparator.comparingLong(EndpointCount::count).reversed())
            .limit(5)
            .toList();

        long memUsed = (long) (sumGauges("jvm.memory.used") / (1024 * 1024));
        long memMax = (long) (sumGauges("jvm.memory.max") / (1024 * 1024));
        long uptime = (long) singleGauge("process.uptime", 0);

        Integer poolActive = optionalGauge("hikaricp.connections.active");
        Integer poolIdle = optionalGauge("hikaricp.connections.idle");
        Integer poolMax = optionalGauge("hikaricp.connections.max");

        // Séries históricas (Prometheus) e logs ao vivo (Loki). Sem a stack configurada/no ar,
        // devolvem vazio e as flags ficam false — o dashboard mostra "Em breve", como antes.
        List<TimePoint> reqSeries = prometheus.queryRange(Q_REQ_PER_MIN, 60, 60);
        boolean timeSeriesAvailable = prometheus.isEnabled() && !reqSeries.isEmpty();

        List<LogLine> logs = loki.recentLogs("{application=\"platform-backend\"}", 50);
        boolean liveLogsAvailable = loki.isEnabled() && !logs.isEmpty();

        return new SystemMetrics(
            total, errors, errorRate, avgLatency,
            s2, s3, s4, s5,
            topEndpoints,
            memUsed, memMax, uptime,
            poolActive, poolIdle, poolMax,
            reqSeries,
            logs,
            timeSeriesAvailable,
            liveLogsAvailable
        );
    }

    /** Soma os valores de todos os gauges com este nome (ex.: jvm.memory.used tem várias áreas). */
    private double sumGauges(String name) {
        return meterRegistry.find(name).gauges().stream()
            .mapToDouble(Gauge::value)
            .filter(v -> v >= 0) // jvm.memory.max pode ser -1 (ilimitado) em alguns pools
            .sum();
    }

    private double singleGauge(String name, double fallback) {
        Gauge g = meterRegistry.find(name).gauge();
        return g != null ? g.value() : fallback;
    }

    private Integer optionalGauge(String name) {
        Gauge g = meterRegistry.find(name).gauge();
        return g != null ? (int) g.value() : null;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
