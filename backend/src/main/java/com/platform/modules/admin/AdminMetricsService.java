package com.platform.modules.admin;

import com.platform.modules.admin.dto.ExamAccessPointResponse;
import com.platform.modules.admin.dto.ExamMetricsResponse;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.ExamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Métricas de utilização das provas para o admin: total de acessos (tentativas iniciadas),
 * usuários distintos, concluídas, % média e a série de acessos por dia.
 */
@Service
@RequiredArgsConstructor
public class AdminMetricsService {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;

    /** Lista TODAS as provas (inclusive sem acessos) com suas métricas. */
    @Transactional(readOnly = true)
    public List<ExamMetricsResponse> listExamMetrics() {
        Map<UUID, long[]> counts = new HashMap<>();   // examId → [total, distinctUsers, finished]
        Map<UUID, Double> avg = new HashMap<>();
        for (Object[] r : examAttemptRepository.aggregateMetricsByExam()) {
            UUID examId = (UUID) r[0];
            counts.put(examId, new long[]{
                ((Number) r[1]).longValue(), ((Number) r[2]).longValue(), ((Number) r[3]).longValue()});
            avg.put(examId, r[4] == null ? null : ((Number) r[4]).doubleValue());
        }

        return examRepository.findForAdmin("", "").stream().map(e -> {
            long[] c = counts.getOrDefault(e.getExamId(), new long[]{0, 0, 0});
            Double a = avg.get(e.getExamId());
            return new ExamMetricsResponse(
                e.getExamId().toString(), e.getExamCode(), e.getName(), e.getExamType(), e.getStatus(),
                c[0], c[1], c[2], a == null ? null : Math.round(a * 100.0) / 100.0);
        }).toList();
    }

    /** Série de acessos (tentativas iniciadas) por dia da prova, nos últimos {@code days} dias. */
    @Transactional(readOnly = true)
    public List<ExamAccessPointResponse> examAccess(UUID examId, int days) {
        int d = Math.min(Math.max(days, 1), 365);
        LocalDate today = LocalDate.now(ZONE);
        LocalDate from = today.minusDays(d - 1L);
        Instant since = from.atStartOfDay(ZONE).toInstant();

        Map<LocalDate, Long> byDay = examAttemptRepository.findStartedAtByExamSince(examId, since).stream()
            .collect(Collectors.groupingBy(ts -> ts.atZone(ZONE).toLocalDate(), Collectors.counting()));

        List<ExamAccessPointResponse> out = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            out.add(new ExamAccessPointResponse(day.toString(), byDay.getOrDefault(day, 0L)));
        }
        return out;
    }
}
