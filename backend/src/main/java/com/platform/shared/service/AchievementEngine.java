package com.platform.shared.service;

import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.TrailNodeRepository;
import com.platform.shared.repository.UserTrailProgressRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Motor de conquistas: avalia e desbloqueia medalhas nos eventos de estudo
 * (finalizar simulado / responder e finalizar roleta). O desbloqueio em si é
 * idempotente (delegado a {@link XpService#unlockAchievement}, que credita o XP
 * da medalha uma única vez). As medalhas de streak (Consistente/Streak 30) ficam
 * no XpService (junto do cálculo de ofensiva).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AchievementEngine {

    private static final int DECOLAGEM_SIMULADOS = 3;
    private static final int MARATONISTA_7D = 5;
    private static final int VELOCISTA_FAST = 50;
    private static final int VELOCISTA_MAX_SECONDS = 30;
    private static final int INCANSAVEL_ANSWERS = 1000;
    private static final int GENIO_CORRECT_STREAK = 20;
    private static final int AJUDA_WRONG_STREAK = 5;
    private static final double ENEM_OURO_PCT = 80.0;
    private static final double PRECISAO_95_PCT = 95.0;

    private final XpService xpService;
    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final RoletaSessionAnswerRepository roletaAnswerRepository;
    private final QuestionRepository questionRepository;
    private final TrailNodeRepository trailNodeRepository;
    private final UserTrailProgressRepository userTrailProgressRepository;
    private final AchievementRepository achievementRepository;

    /** Chamado ao finalizar um simulado. Retorna as conquistas recém-desbloqueadas. */
    @Transactional
    public List<UnlockedAchievement> onSimuladoFinished(User user, UserProgress progress, String examType, double percentage) {
        List<UnlockedAchievement> out = new ArrayList<>();
        if (percentage >= 100.0) unlock(user, progress, "perfeccionista", out);
        if (percentage >= PRECISAO_95_PCT) unlock(user, progress, "precisao_95", out);
        if (examType != null && "ENEM".equalsIgnoreCase(examType.trim())) {
            unlock(user, progress, "enem_2023_bronze", out);                  // concluir um ENEM
            if (percentage >= ENEM_OURO_PCT) unlock(user, progress, "enem_2024_ouro", out); // ENEM 80%+
        }

        UUID uid = user.getId();
        if (examAttemptRepository.countByUserIdAndStatus(uid, "FINISHED") >= DECOLAGEM_SIMULADOS) {
            unlock(user, progress, "decolagem", out);
        }
        Instant weekAgo = Instant.now().minus(7, ChronoUnit.DAYS);
        if (examAttemptRepository.countByUserIdAndStatusAndFinishedAtAfter(uid, "FINISHED", weekAgo) >= MARATONISTA_7D) {
            unlock(user, progress, "maratonista", out);
        }
        if (attemptAnswerRepository.countFastAnswersByUserId(uid, VELOCISTA_MAX_SECONDS) >= VELOCISTA_FAST) {
            unlock(user, progress, "velocista", out);
        }

        evaluateCommon(user, progress, out);
        return out;
    }

    /** Chamado ao finalizar/abandonar uma sessão de roleta. Retorna as recém-desbloqueadas. */
    @Transactional
    public List<UnlockedAchievement> onRoletaFinished(User user, UserProgress progress) {
        List<UnlockedAchievement> out = new ArrayList<>();
        evaluateCommon(user, progress, out);
        return out;
    }

    /** Chamado a cada resposta na roleta (sequências de acerto/erro). Retorna as recém-desbloqueadas. */
    @Transactional
    public List<UnlockedAchievement> onRoletaAnswer(User user, UserProgress progress, int correctStreak, int wrongStreak) {
        List<UnlockedAchievement> out = new ArrayList<>();
        if (correctStreak >= GENIO_CORRECT_STREAK) unlock(user, progress, "genio", out);
        if (wrongStreak >= AJUDA_WRONG_STREAK) unlock(user, progress, "preciso_de_ajuda", out);
        return out;
    }

    // ── Checagens compartilhadas (simulado + roleta) ───────────────────────────────

    private void evaluateCommon(User user, UserProgress progress, List<UnlockedAchievement> out) {
        UUID uid = user.getId();

        long totalAnswers = attemptAnswerRepository.countAnswersByUserId(uid)
            + roletaAnswerRepository.countAnswersByUserId(uid);
        if (totalAnswers >= INCANSAVEL_ANSWERS) unlock(user, progress, "incansavel", out);

        if (progress.getLevel() >= XpService.MAX_LEVEL) unlock(user, progress, "diamante", out);

        if (isTrailComplete(uid)) unlock(user, progress, "aprovado", out);

        if (allSubjectsAnswered(uid)) unlock(user, progress, "explorador", out);
    }

    private boolean isTrailComplete(UUID userId) {
        long nodes = trailNodeRepository.findByActiveTrueOrderByPositionAsc().size();
        if (nodes == 0) return false;
        long done = userTrailProgressRepository.findByIdUserId(userId).stream()
            .filter(p -> "DONE".equals(p.getState()))
            .count();
        return done >= nodes;
    }

    /** Explorador: respondeu ao menos uma questão de cada matéria/área existente. */
    private boolean allSubjectsAnswered(UUID userId) {
        Set<String> all = new HashSet<>(questionRepository.findDistinctSubjects());
        all.removeIf(s -> s == null || s.isBlank());
        if (all.isEmpty()) return false;
        Set<String> answered = new HashSet<>(attemptAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId));
        answered.addAll(roletaAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId));
        return answered.containsAll(all);
    }

    private void unlock(User user, UserProgress progress, String code, List<UnlockedAchievement> out) {
        if (xpService.unlockAchievement(user, progress, code)) {
            achievementRepository.findByCode(code).ifPresent(a ->
                out.add(new UnlockedAchievement(a.getCode(), a.getName(), a.getXpReward(), a.getIcon())));
            log.info("event=achievement_engine_unlocked user_id={} code={}", user.getId(), code);
        }
    }
}
