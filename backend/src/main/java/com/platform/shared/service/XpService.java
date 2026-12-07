package com.platform.shared.service;

import com.platform.shared.entity.Achievement;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserAchievement;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.coins.CoinService;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.modules.league.LeagueService;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.UserAchievementRepository;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class XpService {

    // XP total acumulado necessário para entrar em cada nível (índice = nível - 1).
    // Rebalanceado em 2026-10-12 (antes: 0/500/1500/3500/7000/12000): progressão mais gradual e
    // topo bem mais difícil. Quem já tinha nível maior mantém (o nível gravado é piso — ver credit).
    public static final int[] LEVEL_THRESHOLDS = {0, 800, 2500, 6000, 12000, 25000};
    public static final int MAX_LEVEL = 6;
    public static final int DAILY_LOGIN_XP = 10;

    private static final int STREAK_MILESTONE_7  = 7;
    private static final int STREAK_MILESTONE_30 = 30;

    private final UserProgressRepository userProgressRepository;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final CoinService coinService;
    private final SettingsService settingsService;
    private final RankingService rankingService;
    private final LeagueService leagueService;

    /** Credita XP ao usuário e recalcula nível. Todo XP também acumula na liga da semana. */
    @Transactional
    public void credit(UserProgress progress, int amount, String reason) {
        if (amount <= 0) return;
        progress.setXp(progress.getXp() + amount);
        // O nível nunca cai: com a curva rebalanceada, quem já estava num nível acima do que o XP
        // dá hoje mantém esse nível (piso) até a curva alcançá-lo.
        progress.setLevel(Math.max(progress.getLevel(), calculateLevel(progress.getXp())));
        userProgressRepository.save(progress);
        // Ligas semanais: o mesmo XP conta para a divisão da semana (funil único de XP).
        UUID userId = progress.getUser().getId();
        rankingService.record(RankingBoards.LEAGUE_XP, RankingPeriod.WEEKLY,
            userId, amount, 0L, RankingService.Mode.ADD);
        // Aloca o usuário numa sala da liga no 1º XP da semana (barato após alocado).
        leagueService.ensurePlaced(userId);
        log.info("event=xp_credited user_id={} amount={} reason={} total_xp={} level={}",
            progress.getUser().getId(), amount, reason, progress.getXp(), progress.getLevel());
    }

    /** Calcula o nível a partir do XP total usando a curva progressiva. */
    public static int calculateLevel(int totalXp) {
        for (int i = LEVEL_THRESHOLDS.length - 1; i >= 0; i--) {
            if (totalXp >= LEVEL_THRESHOLDS[i]) return i + 1;
        }
        return 1;
    }

    /** XP que falta para alcançar o próximo nível. Retorna 0 no nível máximo. */
    public static int xpToNextLevel(int totalXp) {
        return xpToNextLevel(totalXp, calculateLevel(totalXp));
    }

    /** Tamanho do degrau do nível atual (XP entre o início do nível e o próximo). Retorna 0 no nível máximo. */
    public static int levelThreshold(int totalXp) {
        return levelThreshold(totalXp, calculateLevel(totalXp));
    }

    /**
     * XP que falta para o próximo nível considerando o nível GRAVADO (que pode estar acima do que a
     * curva dá para o XP — piso pós-rebalanceamento). Retorna 0 no nível máximo.
     */
    public static int xpToNextLevel(int totalXp, int level) {
        int lvl = Math.max(level, calculateLevel(totalXp));
        if (lvl >= MAX_LEVEL) return 0;
        return Math.max(0, LEVEL_THRESHOLDS[lvl] - totalXp);
    }

    /**
     * Degrau do nível atual considerando o nível gravado. Para quem está no piso (XP abaixo do início
     * do nível na curva nova), o degrau é contado desde 0 XP — assim "XP dentro do nível"
     * (degrau − falta) = XP total: nunca negativo e sempre crescente até alcançar o próximo nível.
     * Retorna 0 no nível máximo.
     */
    public static int levelThreshold(int totalXp, int level) {
        int lvl = Math.max(level, calculateLevel(totalXp));
        if (lvl >= MAX_LEVEL) return 0;
        int start = totalXp >= LEVEL_THRESHOLDS[lvl - 1] ? LEVEL_THRESHOLDS[lvl - 1] : 0;
        return LEVEL_THRESHOLDS[lvl] - start;
    }

    /**
     * Atualiza o streak e verifica milestones (7 e 30 dias).
     * Deve ser chamado sempre que o usuário fizer qualquer atividade de estudo (responder questão,
     * concluir sessão). O dia é o do fuso das configurações (BR) — não o do servidor, que roda em UTC
     * (com o fuso do servidor, estudar às 22h e depois às 10h do dia seguinte caía no mesmo "dia").
     *
     * @return true se o streak mudou (primeira atividade do dia); false se já contava hoje.
     */
    @Transactional
    public boolean updateStreak(User user, UserProgress progress) {
        LocalDate today = today();
        LocalDate last = progress.getLastStudyDate();
        if (today.equals(last)) return false; // já contou hoje

        if (last == null || last.isBefore(today.minusDays(1))) {
            progress.setStreakDays(1);
        } else if (last.equals(today.minusDays(1))) {
            progress.setStreakDays(progress.getStreakDays() + 1);
        }
        progress.setLongestStreak(Math.max(progress.getLongestStreak(), progress.getStreakDays()));
        progress.setLastStudyDate(today);

        checkStreakMilestones(user, progress);
        return true;
    }

    /** "Hoje" da gamificação (fuso das configurações, default America/Sao_Paulo). */
    public LocalDate today() {
        return LocalDate.now(settingsService.getZone());
    }

    /**
     * Streak "efetivo" para EXIBIÇÃO (login/dashboard/perfil): o {@code streak_days} persistido só é
     * recalculado ao estudar (em {@link #updateStreak}); na leitura ele fica cru e não decai. Aqui a
     * quebra é aplicada por comparação com {@code today}: se o último estudo foi antes de ontem, a
     * ofensiva quebrou → 0. Não persiste (a persistência ocorre no próximo estudo). Não afeta o recorde.
     */
    public static int effectiveStreak(UserProgress progress, LocalDate today) {
        if (progress == null) return 0;
        LocalDate last = progress.getLastStudyDate();
        if (last == null) return 0;
        // Vale se o último estudo foi hoje ou ontem (ainda dá pra continuar); antes disso, quebrou.
        return last.isBefore(today.minusDays(1)) ? 0 : progress.getStreakDays();
    }

    /**
     * Credita 10 XP de bônus de login diário, no máximo uma vez por dia. Retorna true se concedido.
     *
     * <p><b>Superseded (PD-4):</b> o bônus diário virou o calendário de recompensas
     * ({@code RewardService.claim}, coleta explícita). Método mantido para reuso/compat; não é mais
     * chamado automaticamente ao abrir o perfil.
     */
    @Transactional
    public boolean applyDailyLoginBonus(User user, UserProgress progress) {
        LocalDate today = today();
        if (today.equals(progress.getLastLoginBonusDate())) return false;

        progress.setLastLoginBonusDate(today);
        credit(progress, DAILY_LOGIN_XP, "daily_login");
        int coinBonus = settingsService.getInt(SettingKeys.COINS_DAILY_LOGIN, 10);
        coinService.credit(progress, coinBonus, CoinService.TYPE_DAILY_LOGIN, "daily_login");
        log.info("event=daily_login_bonus user_id={}", user.getId());
        return true;
    }

    /**
     * Desbloqueia um achievement para o usuário e credita seu xpReward, se ainda não desbloqueado.
     * Retorna true se foi desbloqueado nessa chamada.
     */
    @Transactional
    public boolean unlockAchievement(User user, UserProgress progress, String achievementCode) {
        return achievementRepository.findByCode(achievementCode)
            .filter(Achievement::isActive)
            .map(ach -> {
                UserAchievement.Id id = new UserAchievement.Id();
                id.setUserId(user.getId());
                id.setAchievementId(ach.getId());

                if (userAchievementRepository.existsById(id)) return false;

                UserAchievement ua = new UserAchievement();
                ua.setId(id);
                ua.setUnlockedAt(Instant.now());
                userAchievementRepository.save(ua);

                if (ach.getXpReward() > 0) {
                    credit(progress, ach.getXpReward(), "achievement_" + achievementCode);
                }
                log.info("event=achievement_unlocked user_id={} code={} xp_reward={}",
                    user.getId(), achievementCode, ach.getXpReward());
                return true;
            })
            .orElse(false);
    }

    private void checkStreakMilestones(User user, UserProgress progress) {
        int streak = progress.getStreakDays();
        Set<Integer> unlockedIds = userAchievementRepository.findAchievementIdsByUserId(user.getId());

        if (streak >= STREAK_MILESTONE_7) {
            achievementRepository.findByCode("consistente").ifPresent(ach -> {
                if (!unlockedIds.contains(ach.getId())) {
                    unlockAchievement(user, progress, "consistente");
                }
            });
        }
        if (streak >= STREAK_MILESTONE_30) {
            achievementRepository.findByCode("streak_30").ifPresent(ach -> {
                if (!unlockedIds.contains(ach.getId())) {
                    unlockAchievement(user, progress, "streak_30");
                }
            });
        }
    }
}
