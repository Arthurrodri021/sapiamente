package com.platform.modules.admin;

import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.ExamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMetricsServiceTest {

    @Mock ExamRepository examRepository;
    @Mock ExamAttemptRepository examAttemptRepository;

    @InjectMocks AdminMetricsService service;

    @Test
    void listExamMetricsMapsAggregatesAndZeroFillsExamsWithoutAccess() {
        UUID withAccess = UUID.randomUUID();
        UUID noAccess = UUID.randomUUID();
        Exam a = exam(withAccess, "ENEM 2025", "ENEM_2025", "PUBLISHED");
        Exam b = exam(noAccess, "FUVEST", "FUV", "DRAFT");

        when(examAttemptRepository.aggregateMetricsByExam())
            .thenReturn(List.<Object[]>of(new Object[]{withAccess, 10L, 7L, 5L, 68.5}));
        when(examRepository.findForAdmin("", "")).thenReturn(List.of(a, b));

        var r = service.listExamMetrics();

        assertThat(r).hasSize(2);
        var m = r.stream().filter(x -> x.provaId().equals(withAccess.toString())).findFirst().orElseThrow();
        assertThat(m.totalAttempts()).isEqualTo(10);
        assertThat(m.distinctUsers()).isEqualTo(7);
        assertThat(m.finishedAttempts()).isEqualTo(5);
        assertThat(m.avgPercentage()).isEqualTo(68.5);

        var z = r.stream().filter(x -> x.provaId().equals(noAccess.toString())).findFirst().orElseThrow();
        assertThat(z.totalAttempts()).isZero();
        assertThat(z.distinctUsers()).isZero();
        assertThat(z.avgPercentage()).isNull();
    }

    @Test
    void examAccessReturnsContinuousDailySeries() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        when(examAttemptRepository.findStartedAtByExamSince(eq(id), any()))
            .thenReturn(List.of(now, now, now));

        var series = service.examAccess(id, 7);

        assertThat(series).hasSize(7);                                  // série contínua de 7 dias
        assertThat(series.stream().mapToLong(p -> p.count()).sum()).isEqualTo(3);
    }

    private Exam exam(UUID id, String name, String code, String status) {
        Exam e = new Exam();
        e.setExamId(id); e.setName(name); e.setExamCode(code); e.setStatus(status);
        return e;
    }
}
