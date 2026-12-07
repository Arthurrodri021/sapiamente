package com.platform.modules.challenges;

import com.platform.modules.challenges.entity.Challenge;
import com.platform.modules.challenges.entity.UserChallenge;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Motor de progresso dos desafios do aluno. Os pontos de jogo (roleta, simulado) chamam os métodos
 * de evento; o serviço encontra as metas ativas do tipo, avança o progresso no CICLO vigente e, ao
 * bater a meta, credita a recompensa (XP/moedas) uma única vez ({@code completedAt} = idempotência).
 *
 * <p>Roda na transação do caller (consistência do {@code user_progress}); é defensivo — qualquer
 * falha aqui é registrada mas não deve derrubar o fluxo principal (responder/finalizar).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChallengeProgressService {

    private enum Mode { ADD, MAX }

    private final ChallengeRepository challengeRepository;
    private final UserChallengeRepository userChallengeRepository;
    private final UserProgressRepository userProgressRepository;
    private final XpService xpService;
    private final CoinService coinService;
    private final SettingsService settingsService;

    /** Respondeu uma questão sem conteúdo conhecido — meta ANSWER_QUESTIONS (só desafios sem filtro). */
    public void answeredQuestion(UUID userId) {
        answeredQuestion(userId, null);
    }

    /**
     * Respondeu uma questão da disciplina {@code subject} — meta ANSWER_QUESTIONS (+1, cumulativo).
     * Desafios com filtro de conteúdo só avançam se {@code subject} casar; sem filtro contam sempre.
     */
    public void answeredQuestion(UUID userId, String subject) {
        record(userId, Challenge.GOAL_ANSWER_QUESTIONS, Mode.ADD, 1, subject);
    }

    /** Finalizou um simulado — meta FINISH_SIMULADO (+1, cumulativo). Agnóstico de conteúdo. */
    public void finishedSimulado(UUID userId) {
        record(userId, Challenge.GOAL_FINISH_SIMULADO, Mode.ADD, 1, null);
    }

    /** Atingiu uma sequência de acertos sem conteúdo conhecido — meta CORRECT_STREAK (só sem filtro). */
    public void reachedCorrectStreak(UUID userId, int streak) {
        reachedCorrectStreak(userId, streak, null);
    }

    /**
     * Atingiu uma sequência de acertos na disciplina {@code subject} — meta CORRECT_STREAK (recorde, MAX).
     * Desafios com filtro de conteúdo só avançam se {@code subject} casar.
     */
    public void reachedCorrectStreak(UUID userId, int streak, String subject) {
        if (streak <= 0) return;
        record(userId, Challenge.GOAL_CORRECT_STREAK, Mode.MAX, streak, subject);
    }

    /** Ofensiva diária atualizada — meta KEEP_STREAK (maior nº de dias no ciclo, MAX). Agnóstico de conteúdo. */
    public void reachedDailyStreak(UUID userId, int days) {
        if (days <= 0) return;
        record(userId, Challenge.GOAL_KEEP_STREAK, Mode.MAX, days, null);
    }

    /** Roda na transação do caller (mantém o user_progress consistente). Defensivo: nunca propaga erro. */
    private void record(UUID userId, String goalType, Mode mode, int value, String subject) {
        try {
            LocalDate today = LocalDate.now(settingsService.getZone());
            List<Challenge> challenges = challengeRepository.findActiveValidByGoalType(goalType, today);
            for (Challenge c : challenges) {
                if (!matchesContent(c, subject)) continue;
                applyProgress(userId, c, mode, value, today);
            }
        } catch (Exception e) {
            // Nunca derruba o fluxo principal (responder/finalizar); só registra.
            log.warn("challenge progress failed user_id={} goal={}: {}", userId, goalType, e.toString());
        }
    }

    /**
     * Desafio sem filtro de conteúdo casa qualquer evento; com filtro, só casa quando o subject do
     * evento é igual (ignorando caixa/espaços). Evento sem subject nunca casa um desafio filtrado.
     */
    private boolean matchesContent(Challenge c, String subject) {
        String filter = c.getContentFilter();
        if (filter == null || filter.isBlank()) return true;
        if (subject == null || subject.isBlank()) return false;
        return filter.trim().equalsIgnoreCase(subject.trim());
    }

    private void applyProgress(UUID userId, Challenge c, Mode mode, int value, LocalDate today) {
        String cycle = cycleFor(c.getScope(), today);
        UserChallenge uc = userChallengeRepository
            .findByUserIdAndChallengeIdAndCycle(userId, c.getId(), cycle)
            .orElseGet(() -> UserChallenge.builder()
                .userId(userId).challengeId(c.getId()).cycle(cycle).progress(0).build());

        if (uc.getCompletedAt() != null) return; // já concluído neste ciclo — nada a fazer

        int newProgress = mode == Mode.ADD ? uc.getProgress() + value : Math.max(uc.getProgress(), value);
        uc.setProgress(newProgress);
        uc.setUpdatedAt(Instant.now());

        if (newProgress >= c.getGoalTarget()) {
            uc.setCompletedAt(Instant.now());
            creditReward(userId, c, cycle);
        }
        userChallengeRepository.save(uc);
    }

    /** Credita XP + moedas da meta (uma vez, na conclusão). Reusa o mesmo user_progress da transação. */
    private void creditReward(UUID userId, Challenge c, String cycle) {
        if (c.getRewardXp() <= 0 && c.getRewardCoins() <= 0) {
            log.info("event=challenge_completed user_id={} challenge={} cycle={} reward=none", userId, c.getCode(), cycle);
            return;
        }
        UserProgress progress = userProgressRepository.findByUserId(userId).orElse(null);
        if (progress == null) return;
        if (c.getRewardXp() > 0) xpService.credit(progress, c.getRewardXp(), "challenge:" + c.getCode());
        if (c.getRewardCoins() > 0) {
            coinService.credit(progress, c.getRewardCoins(), CoinService.TYPE_CHALLENGE_REWARD, c.getCode());
        }
        userProgressRepository.save(progress);
        log.info("event=challenge_completed user_id={} challenge={} cycle={} reward_xp={} reward_coins={}",
            userId, c.getCode(), cycle, c.getRewardXp(), c.getRewardCoins());
    }

    /** Chave de ciclo: WEEKLY → semana ISO; senão (DAILY) → dia. Reusa a lógica do ranking. */
    private String cycleFor(String scope, LocalDate today) {
        RankingPeriod period = Challenge.SCOPE_WEEKLY.equals(scope) ? RankingPeriod.WEEKLY : RankingPeriod.DAILY;
        return period.cycleKey(today);
    }
}
