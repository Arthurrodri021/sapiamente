package com.platform.modules.dashboard;

import com.platform.modules.dashboard.dto.DashboardResponse;
import com.platform.modules.dashboard.dto.PerformanceHistoryResponse;
import com.platform.modules.exams.entity.ExamAttempt;
import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.roleta.RoletaService;
import com.platform.modules.roleta.dto.TrilhaItem;
import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.sections.StudySection;
import java.util.ArrayList;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.entity.UserAchievement;
import com.platform.config.RoletaConfig;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.UserAchievementRepository;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final PlanResolverService planResolverService;
    private final RoletaConfig roletaConfig;
    private final RoletaService roletaService;
    private final UserPreferencesRepository userPreferencesRepository;
    private final SettingsService settingsService;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        long completedCount = examAttemptRepository.countByUserIdAndStatus(user.getId(), "FINISHED");
        Double avgAccuracy = examAttemptRepository.findAveragePercentageByUserIdAndStatus(user.getId(), "FINISHED");
        List<ExamAttempt> recent = examAttemptRepository.findTop5ByUserIdAndStatusOrderByFinishedAtDesc(user.getId(), "FINISHED");

        List<DashboardResponse.RecentAttempt> recentAttempts = recent.stream()
            .map(a -> new DashboardResponse.RecentAttempt(
                a.getId().toString(),
                a.getExamTitle(),
                a.getPercentage(),
                a.getFinishedAt() != null ? a.getFinishedAt().toString() : null
            ))
            .toList();

        List<ExamAttempt> historyAttempts = examAttemptRepository
            .findTop20ByUserIdAndStatusOrderByFinishedAtAsc(user.getId(), "FINISHED");

        List<DashboardResponse.RecentAttempt> performanceHistory = historyAttempts.stream()
            .map(a -> new DashboardResponse.RecentAttempt(
                a.getId().toString(),
                a.getExamTitle(),
                a.getPercentage(),
                a.getFinishedAt() != null ? a.getFinishedAt().toString() : null
            ))
            .toList();

        String trend = calculateTrend(historyAttempts.stream()
            .map(a -> new PerformanceHistoryResponse.PerformancePoint(
                a.getId().toString(), a.getExamTitle(), a.getPercentage(),
                a.getFinishedAt() != null ? a.getFinishedAt().toString() : null))
            .toList());

        List<String> subjectsByAccuracy = attemptAnswerRepository
            .findSubjectsOrderedByAccuracy(user.getId(), PageRequest.of(0, 1));
        String strongSubject = subjectsByAccuracy.isEmpty() ? null : subjectsByAccuracy.get(0);

        List<String> weakSubjects = attemptAnswerRepository
            .findWeakSubjects(user.getId(), PageRequest.of(0, 3));

        // Conquistas (com data de desbloqueio para o painel de hover)
        Map<Integer, Instant> unlockedAtById = userAchievementRepository.findByIdUserId(user.getId()).stream()
            .collect(Collectors.toMap(ua -> ua.getId().getAchievementId(), UserAchievement::getUnlockedAt, (a, b) -> a));
        Set<Integer> unlockedIds = unlockedAtById.keySet();
        List<DashboardResponse.AchievementDto> achievements = achievementRepository
            .findByActiveTrueOrderByIdAsc().stream()
            .filter(a -> !a.isSecret() || unlockedIds.contains(a.getId()))
            .map(a -> {
                Instant ts = unlockedAtById.get(a.getId());
                return new DashboardResponse.AchievementDto(
                    a.getCode(), a.getName(), a.getIcon(), a.getXpReward(),
                    unlockedIds.contains(a.getId()),
                    a.getDescription(),
                    ts != null ? ts.toString() : null
                );
            })
            .toList();

        // Trilha de progresso = trilhas jogáveis reais da seção (PD-3.1), na ordem de desbloqueio
        // por XP. Cada nó é uma trilha; o estado deriva do XP total (o front recalcula ao vivo e
        // desenha os 5 subníveis entre os nós). unlockXp da trilha na posição i = i * passo.
        int totalXp = progress.getXp();
        // Só as trilhas da PROGRESSÃO por XP entram na trilha de progresso: exclui a Trilha Infinita e
        // as roletas curadas do admin (ambas "sempre liberadas", requiredLevel=0), que não têm limiar de
        // XP crescente. Incluí-las quebrava o cálculo visual de posição no front (unlockXp[1]-unlockXp[0]=0
        // → passo zero → a posição pulava para o último nó, ex.: "nível 41").
        List<TrilhaItem> trilhas = roletaService.getTrilhas(email).stream()
            .filter(t -> !t.infinite() && t.requiredLevel() >= 1)
            .toList();
        // Seção atual (módulo) para o seletor na Trilha de progresso: resolve o valor guardado
        // (aceita id ou família, ex.: ENEM/FUVEST → VESTIBULAR). "" = todas.
        StudySection currentSection = StudySection.resolve(userPreferencesRepository.findById(user.getId())
            .map(UserPreferences::getPreferredExamType).orElse(""));
        String sectionId = currentSection != null ? currentSection.id() : "";
        List<DashboardResponse.TrailNodeDto> trail = new ArrayList<>();
        for (int i = 0; i < trilhas.size(); i++) {
            TrilhaItem t = trilhas.get(i);
            boolean unlocked = totalXp >= t.unlockXp();
            boolean nextUnlocked = (i + 1 < trilhas.size()) && totalXp >= trilhas.get(i + 1).unlockXp();
            String state = !unlocked ? "LOCKED" : (nextUnlocked ? "DONE" : "CURRENT");
            trail.add(new DashboardResponse.TrailNodeDto(
                t.id(), t.name(), t.emoji(), i + 1, t.unlockXp(), state));
        }

        Double avgTimePerQuestion = attemptAnswerRepository.findAvgTimePerQuestionByUserId(user.getId());
        Long totalStudySeconds = attemptAnswerRepository.sumTimeSpentByUserId(user.getId());

        return new DashboardResponse(
            new DashboardResponse.UserInfo(
                user.getName(),
                planResolverService.resolveActivePlanId(user.getId()),
                progress.getLevel(), progress.getXp(), XpService.effectiveStreak(progress, LocalDate.now(settingsService.getZone())),
                progress.getCoins(),
                progress.getLives(),
                roletaConfig.getMaxLives(),
                XpService.xpToNextLevel(progress.getXp(), progress.getLevel()),
                XpService.levelThreshold(progress.getXp(), progress.getLevel()),
                progress.getLongestStreak()
            ),
            new DashboardResponse.Summary(
                (int) completedCount,
                avgAccuracy != null ? avgAccuracy : 0.0,
                avgTimePerQuestion != null ? Math.round(avgTimePerQuestion * 10.0) / 10.0 : 0.0,
                totalStudySeconds != null ? totalStudySeconds : 0L
            ),
            weakSubjects,
            strongSubject,
            recentAttempts,
            achievements,
            trail,
            performanceHistory,
            trend,
            sectionId
        );
    }

    @Transactional(readOnly = true)
    public PerformanceHistoryResponse getPerformanceHistory(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        List<ExamAttempt> attempts = examAttemptRepository
            .findByUserIdAndStatusOrderByFinishedAtAsc(user.getId(), "FINISHED");

        ZoneId zoneBr = ZoneId.of("America/Sao_Paulo");

        // Group by calendar day (Brazil timezone) — one point per day, averaged
        Map<String, List<ExamAttempt>> byDay = attempts.stream()
            .filter(a -> a.getFinishedAt() != null)
            .collect(Collectors.groupingBy(
                a -> a.getFinishedAt().atZone(zoneBr).toLocalDate().toString(),
                TreeMap::new,
                Collectors.toList()
            ));

        List<PerformanceHistoryResponse.PerformancePoint> points = byDay.entrySet().stream()
            .map(e -> {
                double avg = e.getValue().stream()
                    .mapToDouble(ExamAttempt::getPercentage)
                    .average()
                    .orElse(0.0);
                int count = e.getValue().size();
                return new PerformanceHistoryResponse.PerformancePoint(
                    e.getKey(),
                    count + (count == 1 ? " simulado" : " simulados"),
                    Math.round(avg * 10.0) / 10.0,
                    e.getKey() + "T12:00:00Z"
                );
            })
            .toList();

        double avg = points.stream()
            .mapToDouble(PerformanceHistoryResponse.PerformancePoint::percentage)
            .average()
            .orElse(0.0);

        return new PerformanceHistoryResponse(
            points,
            Math.round(avg * 100.0) / 100.0,
            calculateTrend(points)
        );
    }

    private String calculateTrend(List<PerformanceHistoryResponse.PerformancePoint> points) {
        if (points.size() < 4) return "STABLE";
        int mid = points.size() / 2;
        double firstHalf = points.subList(0, mid).stream()
            .mapToDouble(PerformanceHistoryResponse.PerformancePoint::percentage)
            .average().orElse(0.0);
        double secondHalf = points.subList(mid, points.size()).stream()
            .mapToDouble(PerformanceHistoryResponse.PerformancePoint::percentage)
            .average().orElse(0.0);
        if (secondHalf > firstHalf + 5) return "IMPROVING";
        if (secondHalf < firstHalf - 5) return "DECLINING";
        return "STABLE";
    }
}
