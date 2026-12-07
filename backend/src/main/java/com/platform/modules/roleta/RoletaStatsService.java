package com.platform.modules.roleta;

import com.platform.modules.roleta.dto.RoletaStatsResponse;
import com.platform.modules.roleta.entity.RoletaSession;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Evolução de desempenho na Roleta (#9). Agrega as sessões FINISHED do usuário em Java
 * (portável H2/Postgres, como o histórico do dashboard): totais, acurácia por dia e por área.
 */
@Service
@RequiredArgsConstructor
public class RoletaStatsService {

    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");

    private final RoletaSessionRepository sessionRepository;
    private final RoletaSessionAnswerRepository answerRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public RoletaStatsResponse getStats(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        List<RoletaSession> sessions = sessionRepository.findByUserIdAndStatus(user.getId(), "FINISHED");

        int totalSessions = sessions.size();
        int totalAnswered = sessions.stream().mapToInt(RoletaSession::getTotalAnswered).sum();
        int totalCorrect = sessions.stream().mapToInt(RoletaSession::getTotalCorrect).sum();
        int totalXp = sessions.stream().mapToInt(RoletaSession::getSessionXp).sum();
        int totalCoins = sessions.stream().mapToInt(RoletaSession::getSessionCoins).sum();
        int bestStreak = sessions.stream().mapToInt(RoletaSession::getCorrectStreak).max().orElse(0);
        double accuracy = pct(totalCorrect, totalAnswered);

        // Acurácia por dia (fuso BR) — uma bolinha por dia.
        Map<LocalDate, int[]> byDay = new TreeMap<>();
        for (RoletaSession s : sessions) {
            if (s.getFinishedAt() == null) continue;
            LocalDate day = s.getFinishedAt().atZone(BR).toLocalDate();
            int[] agg = byDay.computeIfAbsent(day, k -> new int[2]);
            agg[0] += s.getTotalAnswered();
            agg[1] += s.getTotalCorrect();
        }
        List<RoletaStatsResponse.DayStat> accuracyByDay = new ArrayList<>();
        for (Map.Entry<LocalDate, int[]> e : byDay.entrySet()) {
            accuracyByDay.add(new RoletaStatsResponse.DayStat(
                e.getKey().toString(), e.getValue()[0], e.getValue()[1], pct(e.getValue()[1], e.getValue()[0])));
        }

        // Desempenho por área (mapeia disciplina → área).
        Map<String, int[]> byAreaAgg = new LinkedHashMap<>();
        for (String key : List.of("HUMANAS", "EXATAS", "LINGUAGENS", "OUTROS")) byAreaAgg.put(key, new int[2]);
        for (Object[] row : answerRepository.findSubjectStatsForUser(user.getId())) {
            String subject = (String) row[0];
            int answered = ((Number) row[1]).intValue();
            int correct = row[2] != null ? ((Number) row[2]).intValue() : 0;
            SubjectArea area = SubjectArea.resolve(subject);
            String key = area != null ? area.name() : "OUTROS";
            int[] agg = byAreaAgg.get(key);
            agg[0] += answered;
            agg[1] += correct;
        }
        List<RoletaStatsResponse.AreaStat> byArea = new ArrayList<>();
        for (Map.Entry<String, int[]> e : byAreaAgg.entrySet()) {
            if (e.getValue()[0] == 0) continue; // só áreas com respostas
            byArea.add(new RoletaStatsResponse.AreaStat(
                e.getKey(), e.getValue()[0], e.getValue()[1], pct(e.getValue()[1], e.getValue()[0])));
        }

        return new RoletaStatsResponse(totalSessions, totalAnswered, totalCorrect, accuracy,
            totalXp, totalCoins, bestStreak, accuracyByDay, byArea);
    }

    private static double pct(int correct, int answered) {
        return answered > 0 ? Math.round(correct * 10000.0 / answered) / 100.0 : 0.0;
    }
}
