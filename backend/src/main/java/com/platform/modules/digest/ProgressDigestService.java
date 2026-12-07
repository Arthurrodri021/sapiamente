package com.platform.modules.digest;

import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * E-mail periódico de evolução (réplica resumida do dashboard): quantos simulados concluídos,
 * % média de acerto e tempo estudado no período. Só é enviado a quem estudou no período (ao
 * menos 1 simulado concluído) e respeita {@code notifySimulados} (reaproveitado como opt-out
 * geral) + {@code digestFrequency} (WEEKLY|MONTHLY, escolhida pelo aluno em Perfil).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgressDigestService {

    private static final int WEEKLY_WINDOW_DAYS = 7;
    private static final int MONTHLY_WINDOW_DAYS = 30;

    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final UserRepository userRepository;
    private final EmailProvider emailProvider;

    /** Envia o resumo a todos os elegíveis na frequência dada. Retorna quantos e-mails foram enviados. */
    @Transactional(readOnly = true)
    public int sendDigests(String frequency) {
        int windowDays = "MONTHLY".equals(frequency) ? MONTHLY_WINDOW_DAYS : WEEKLY_WINDOW_DAYS;
        String periodLabel = "MONTHLY".equals(frequency) ? "no último mês" : "na última semana";
        Instant since = Instant.now().minus(windowDays, ChronoUnit.DAYS);

        List<UUID> candidateUserIds = examAttemptRepository.findDistinctUserIdsWithFinishedAttemptsSince(since);
        int sent = 0;
        for (UUID userId : candidateUserIds) {
            if (sendDigestIfEligible(userId, frequency, since, periodLabel)) {
                sent++;
            }
        }
        log.info("event=progress_digest_batch_sent frequency={} candidates={} sent={}",
            frequency, candidateUserIds.size(), sent);
        return sent;
    }

    private boolean sendDigestIfEligible(UUID userId, String frequency, Instant since, String periodLabel) {
        UserPreferences prefs = userPreferencesRepository.findById(userId).orElse(null);
        boolean notifyEnabled = prefs == null || prefs.isNotifySimulados();
        String userFrequency = prefs == null ? UserPreferences.DEFAULT_DIGEST_FREQUENCY : prefs.getDigestFrequency();
        if (!notifyEnabled || !frequency.equals(userFrequency)) {
            return false;
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !"ACTIVE".equals(user.getStatus()) || user.getEmail() == null) {
            return false;
        }

        long completedAttempts = examAttemptRepository.countByUserIdAndStatusAndFinishedAtAfter(userId, "FINISHED", since);
        if (completedAttempts == 0) {
            return false;
        }

        double averageAccuracy = examAttemptRepository.findAveragePercentageByUserIdSince(userId, since);
        long totalTimeSeconds = attemptAnswerRepository.sumTimeSpentByUserIdSince(userId, since);

        emailProvider.sendProgressDigest(user.getEmail(), user.getName(), periodLabel,
            (int) completedAttempts, averageAccuracy, totalTimeSeconds);
        return true;
    }
}
