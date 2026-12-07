package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminDashboardDtos.DashboardResponse;
import com.platform.modules.admin.observability.LokiQueryClient;
import com.platform.modules.admin.observability.ObservabilityConfig;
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
import com.platform.shared.repository.UserRepository;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock UserRepository userRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock ExamRepository examRepository;
    @Mock QuestionRepository questionRepository;
    @Mock ExamAttemptRepository attemptRepository;
    @Mock QuestionReportRepository reportRepository;
    @Mock CouponRepository couponRepository;
    @Mock PlanRepository planRepository;

    private SimpleMeterRegistry registry;
    private AdminDashboardService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        // Observabilidade desativada (URLs vazias) => clients em no-op, flags de séries/logs = false.
        ObservabilityConfig obs = new ObservabilityConfig();
        PrometheusQueryClient prometheus = new PrometheusQueryClient(obs);
        LokiQueryClient loki = new LokiQueryClient(obs);
        service = new AdminDashboardService(userRepository, subscriptionRepository, examRepository,
            questionRepository, attemptRepository, reportRepository, couponRepository, planRepository, registry,
            prometheus, loki);
    }

    private void stubOperational() {
        when(userRepository.count()).thenReturn(100L);
        when(userRepository.countByCreatedAtAfter(any())).thenReturn(5L, 12L); // 7d, 30d
        when(attemptRepository.countDistinctActiveUsersSince(any())).thenReturn(8L);
        when(examRepository.count()).thenReturn(10L);
        when(examRepository.countByStatus("PUBLISHED")).thenReturn(7L);
        when(questionRepository.count()).thenReturn(450L);
        when(attemptRepository.countByStartedAtAfter(any())).thenReturn(3L, 20L); // hoje, semana
        when(attemptRepository.count()).thenReturn(200L);
        when(reportRepository.countByStatus("OPEN")).thenReturn(2L);

        Coupon active = Coupon.builder().code("A").discountPct(10).maxUses(100).usedCount(1)
            .validUntil(LocalDate.now().plusDays(5)).build();
        Coupon expired = Coupon.builder().code("B").discountPct(10).maxUses(100).usedCount(1)
            .validUntil(LocalDate.now().minusDays(2)).build(); // minusDays(2): evita flaky na fronteira de data
        when(couponRepository.findAll()).thenReturn(List.of(active, expired));

        when(subscriptionRepository.findByStatus("ACTIVE")).thenReturn(List.of(
            Subscription.builder().planId("premium-monthly").status("ACTIVE").build(),
            Subscription.builder().planId("premium-annual").status("ACTIVE").build()));
        when(planRepository.findAll()).thenReturn(List.of(
            Plan.builder().id("premium-monthly").name("Premium Mensal").billingCycle("MONTHLY").price(new BigDecimal("29.90")).build(),
            Plan.builder().id("premium-annual").name("Premium Anual").billingCycle("ANNUAL").price(new BigDecimal("299.00")).build()));
    }

    @Test
    void operational_mapsCountsAndComputesMrr() {
        stubOperational();

        DashboardResponse res = service.getDashboard();
        var op = res.operational();

        assertThat(op.totalUsers()).isEqualTo(100);
        assertThat(op.newUsers7d()).isEqualTo(5);
        assertThat(op.newUsers30d()).isEqualTo(12);
        assertThat(op.activeUsersToday()).isEqualTo(8);
        assertThat(op.publishedExams()).isEqualTo(7);
        assertThat(op.totalQuestions()).isEqualTo(450);
        assertThat(op.attemptsToday()).isEqualTo(3);
        assertThat(op.attemptsWeek()).isEqualTo(20);
        assertThat(op.pendingReports()).isEqualTo(2);
        assertThat(op.activeCoupons()).isEqualTo(1); // só o não-expirado
        assertThat(op.activeSubscriptions()).isEqualTo(2);
        // MRR = 29.90 (mensal) + 299.00/12 (24.92) = 54.82
        assertThat(op.estimatedMonthlyRevenue()).isEqualByComparingTo("54.82");
        assertThat(op.planBreakdown()).hasSize(2);
    }

    @Test
    void system_ignoresActuatorAndUnknownUris() {
        stubOperational();
        Timer api = Timer.builder("http.server.requests").tag("status", "200").tag("uri", "/api/a").register(registry);
        api.record(10, TimeUnit.MILLISECONDS);
        Timer scrape = Timer.builder("http.server.requests").tag("status", "200").tag("uri", "/actuator/prometheus").register(registry);
        scrape.record(1, TimeUnit.MILLISECONDS);
        scrape.record(1, TimeUnit.MILLISECONDS);
        Timer bot = Timer.builder("http.server.requests").tag("status", "404").tag("uri", "UNKNOWN").register(registry);
        bot.record(1, TimeUnit.MILLISECONDS);

        var sys = service.getDashboard().system();

        assertThat(sys.totalRequests()).isEqualTo(1);
        assertThat(sys.status4xx()).isZero();
        assertThat(sys.errorRatePct()).isEqualTo(0.0);
        assertThat(sys.topEndpoints()).extracting(e -> e.uri()).containsExactly("/api/a");
    }

    @Test
    void system_readsHttpMetricsFromMicrometer() {
        stubOperational();
        Timer ok = Timer.builder("http.server.requests").tag("status", "200").tag("uri", "/api/a").register(registry);
        ok.record(10, TimeUnit.MILLISECONDS);
        ok.record(20, TimeUnit.MILLISECONDS);
        ok.record(30, TimeUnit.MILLISECONDS);
        Timer err = Timer.builder("http.server.requests").tag("status", "500").tag("uri", "/api/b").register(registry);
        err.record(5, TimeUnit.MILLISECONDS);

        var sys = service.getDashboard().system();

        assertThat(sys.totalRequests()).isEqualTo(4);
        assertThat(sys.status2xx()).isEqualTo(3);
        assertThat(sys.status5xx()).isEqualTo(1);
        assertThat(sys.errorRequests()).isEqualTo(1);
        assertThat(sys.errorRatePct()).isEqualTo(25.0);
        assertThat(sys.topEndpoints()).isNotEmpty();
        assertThat(sys.topEndpoints().get(0).uri()).isEqualTo("/api/a");
        assertThat(sys.topEndpoints().get(0).count()).isEqualTo(3);
        assertThat(sys.timeSeriesAvailable()).isFalse();
        assertThat(sys.liveLogsAvailable()).isFalse();
    }

    @Test
    void system_emptyRegistry_returnsZeros() {
        stubOperational();

        var sys = service.getDashboard().system();

        assertThat(sys.totalRequests()).isZero();
        assertThat(sys.errorRatePct()).isZero();
        assertThat(sys.avgLatencyMs()).isZero();
        assertThat(sys.dbPoolMax()).isNull();
    }
}
