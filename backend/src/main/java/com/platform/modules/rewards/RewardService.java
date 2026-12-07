package com.platform.modules.rewards;

import com.platform.modules.avatars.AvatarCollectionService;
import com.platform.modules.avatars.dto.AvatarPrize;
import com.platform.modules.powerup.PowerUpService;
import com.platform.modules.powerup.dto.PowerUpPrize;
import com.platform.modules.rewards.dto.RewardCalendarResponse;
import com.platform.modules.rewards.dto.RewardCalendarResponse.RewardDay;
import com.platform.modules.rewards.dto.RewardCalendarResponse.WeekDay;
import com.platform.modules.rewards.dto.RewardClaimResponse;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Calendário de recompensas por login (PD-4), <b>corrido</b>: a tira é a semana do calendário, de
 * segunda (dia 1) a domingo (dia 7), e cada dia dá o prêmio daquele dia da semana:
 * seg/ter/sáb = moedas · qua = ícone novo (sazonal na época, senão um animal ainda não ganho) ·
 * qui = power-up da Trilha · sex = coração (Free; Premium recebe moedas) · dom = presente semanal
 * (voucher de simulado grátis + moedas). Sem ícone/power-up a dar, o dia vira moedas.
 * A cada 30 dias coletados (cumulativo), um marco mensal.
 *
 * <p>Só é possível coletar o prêmio de HOJE. Os dias já passados da semana aparecem como coletados,
 * "recompensa não coletada" (acessou e não coletou — não dá mais para coletar) ou perdidos (não
 * acessou). Os acessos por dia vêm de {@code user_activity_days} (ver {@link ActivityDayService}).
 *
 * <p>A coleta é explícita, via {@code POST /api/rewards/claim} (idempotente por dia, fuso das
 * configurações).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RewardService {

    static final int CYCLE_DAYS = 7;
    static final int MONTHLY_PERIOD = 30;
    static final int AVATAR_DAY = 3;  // quarta: ícone novo
    static final int POWERUP_DAY = 4; // quinta: power-up da Trilha
    static final int HEART_DAY = 5;   // sexta: concede 1 coração (só Free)
    static final int WEEKLY_DAY = 7;  // domingo: presente semanal (voucher)
    private static final int DAILY_COIN_STEP = 5;

    /** Estados de um dia na tira da semana. */
    static final String ST_CLAIMED = "CLAIMED";         // coletou
    static final String ST_AVAILABLE = "AVAILABLE";     // hoje, ainda não coletou
    static final String ST_NOT_CLAIMED = "NOT_CLAIMED"; // dia passado: acessou e não coletou
    static final String ST_MISSED = "MISSED";           // dia passado: não acessou
    static final String ST_UPCOMING = "UPCOMING";       // dia futuro
    static final String ST_NONE = "NONE";               // antes do cadastro

    /** Tipo de prêmio de um dia da tira. */
    static final String KIND_COINS = "COINS";
    static final String KIND_AVATAR = "AVATAR";
    static final String KIND_POWERUP = "POWERUP";
    static final String KIND_HEART = "HEART";
    static final String KIND_VOUCHER = "VOUCHER";

    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final XpService xpService;
    private final CoinService coinService;
    private final HeartsService heartsService;
    private final PlanResolverService planResolver;
    private final SettingsService settingsService;
    private final UserActivityDayRepository activityDayRepository;
    private final AvatarCollectionService avatarCollectionService;
    private final PowerUpService powerUpService;

    @Transactional(readOnly = true)
    public RewardCalendarResponse getCalendar(String email) {
        return getCalendar(email, LocalDate.now(settingsService.getZone()));
    }

    RewardCalendarResponse getCalendar(String email, LocalDate today) {
        User user = findUser(email);
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<LocalDate, UserActivityDay> activity = activityDayRepository
            .findByUserIdAndActivityDateBetween(user.getId(), monday, monday.plusDays(CYCLE_DAYS - 1))
            .stream().collect(Collectors.toMap(UserActivityDay::getActivityDate, a -> a, (a, b) -> a));
        // A coleta de hoje também fica no progresso (cobre coletas de antes desta versão).
        boolean claimedToday = today.equals(progress.getLastLoginBonusDate())
            || isClaimed(activity.get(today));
        LocalDate signupDay = user.getCreatedAt() != null
            ? user.getCreatedAt().atZone(settingsService.getZone()).toLocalDate() : null;

        int base = settingsService.getInt(SettingKeys.REWARDS_DAILY_BASE_COINS, 10);
        int weeklyCoins = settingsService.getInt(SettingKeys.REWARDS_WEEKLY_GIFT_COINS, 60);
        boolean weeklyVoucher = settingsService.getInt(SettingKeys.REWARDS_WEEKLY_VOUCHER_COUNT, 1) > 0;
        boolean premium = planResolver.isPremium(user.getId());
        List<RewardDay> days = new ArrayList<>();
        List<WeekDay> week = new ArrayList<>();
        for (int d = 1; d <= CYCLE_DAYS; d++) {
            LocalDate date = monday.plusDays(d - 1);
            days.add(rewardDay(d, date, user.getId(), premium, base, weeklyCoins, weeklyVoucher));
            week.add(new WeekDay(d, date.toString(),
                dayStatus(date, today, claimedToday, activity.get(date), signupDay)));
        }

        int total = progress.getRewardTotalDays();
        int daysToMonthly = MONTHLY_PERIOD - (total % MONTHLY_PERIOD);
        return new RewardCalendarResponse(days, progress.getRewardDayIndex(),
            weekDay(today), claimedToday, !claimedToday,
            progress.getFreeSimuladoVouchers(), total, daysToMonthly, week);
    }

    @Transactional
    public RewardClaimResponse claim(String email) {
        return claim(email, LocalDate.now(settingsService.getZone()));
    }

    RewardClaimResponse claim(String email, LocalDate today) {
        User user = findUser(email);
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        // Idempotente: já coletou hoje → nada é creditado. O UPDATE condicional é a trava contra
        // cliques duplos concorrentes; a data no progresso cobre coletas de antes desta versão.
        activityDayRepository.insertIfAbsent(user.getId(), today);
        if (today.equals(progress.getLastLoginBonusDate())
            || activityDayRepository.markClaimed(user.getId(), today, Instant.now()) == 0) {
            return new RewardClaimResponse(false, progress.getRewardDayIndex(), 0, 0, 0, 0, false,
                progress.getFreeSimuladoVouchers(), progress.getRewardTotalDays(), null, null);
        }

        // Corrido: o prêmio é o do dia da semana (segunda = 1 … domingo = 7), sem reset por dia pulado.
        int day = weekDay(today);
        int total = progress.getRewardTotalDays() + 1;

        int base = settingsService.getInt(SettingKeys.REWARDS_DAILY_BASE_COINS, 10);
        int weeklyCoins = settingsService.getInt(SettingKeys.REWARDS_WEEKLY_GIFT_COINS, 60);
        boolean premium = planResolver.isPremium(user.getId());
        int coins = coinsForDay(day, base, weeklyCoins);
        int vouchers = (day == WEEKLY_DAY)
            ? settingsService.getInt(SettingKeys.REWARDS_WEEKLY_VOUCHER_COUNT, 1) : 0;

        // Dias de item: o item SUBSTITUI as moedas do dia; sem item a dar, o dia vira moedas.
        AvatarPrize avatar = null;
        PowerUpPrize powerUp = null;
        int hearts = 0;
        if (day == AVATAR_DAY) {
            avatar = avatarCollectionService.grantForReward(user.getId(), today).orElse(null);
            if (avatar != null) coins = 0;
        } else if (day == POWERUP_DAY) {
            powerUp = powerUpService.grantForReward(user.getId(), premium).orElse(null);
            if (powerUp != null) coins = 0;
        } else if (day == HEART_DAY && !premium) {
            hearts = 1;
            coins = 0;
        }

        boolean monthlyGift = total % MONTHLY_PERIOD == 0;
        if (monthlyGift) {
            coins += settingsService.getInt(SettingKeys.REWARDS_MONTHLY_BONUS_COINS, 200);
            vouchers += settingsService.getInt(SettingKeys.REWARDS_MONTHLY_VOUCHER_COUNT, 1);
        }
        int xp = XpService.DAILY_LOGIN_XP;
        xpService.credit(progress, xp, "daily_reward");
        if (coins > 0) {
            coinService.credit(progress, coins, CoinService.TYPE_DAILY_LOGIN, "daily_reward:d" + day);
        }
        if (vouchers > 0) {
            progress.setFreeSimuladoVouchers(progress.getFreeSimuladoVouchers() + vouchers);
        }
        if (hearts > 0) {
            heartsService.addPurchased(user.getId(), progress, hearts);
        }
        progress.setLastLoginBonusDate(today);
        progress.setRewardDayIndex(day);
        progress.setRewardTotalDays(total);
        userProgressRepository.save(progress);

        log.info("event=reward_claimed user_id={} day={} coins={} vouchers={} hearts={} avatar={} powerup={} monthly={} total={}",
            user.getId(), day, coins, vouchers, hearts, avatar != null ? avatar.id() : null,
            powerUp != null ? powerUp.code() : null, monthlyGift, total);
        return new RewardClaimResponse(true, day, coins, xp, vouchers, hearts, monthlyGift,
            progress.getFreeSimuladoVouchers(), total, avatar, powerUp);
    }

    /** Posição do dia na tira: segunda = 1 … domingo = 7. */
    static int weekDay(LocalDate date) {
        return date.getDayOfWeek().getValue();
    }

    private String dayStatus(LocalDate date, LocalDate today, boolean claimedToday,
                             UserActivityDay activity, LocalDate signupDay) {
        if (date.isAfter(today)) return ST_UPCOMING;
        if (date.equals(today)) return claimedToday ? ST_CLAIMED : ST_AVAILABLE;
        if (isClaimed(activity)) return ST_CLAIMED;
        if (activity != null) return ST_NOT_CLAIMED;
        if (signupDay != null && date.isBefore(signupDay)) return ST_NONE;
        return ST_MISSED;
    }

    private static boolean isClaimed(UserActivityDay a) {
        return a != null && a.getRewardClaimedAt() != null;
    }

    /** O que um dia da tira concede para este aluno (prévia; a coleta decide de fato). */
    private RewardDay rewardDay(int d, LocalDate date, UUID userId, boolean premium,
                                int base, int weeklyCoins, boolean weeklyVoucher) {
        int coins = coinsForDay(d, base, weeklyCoins);
        int xp = XpService.DAILY_LOGIN_XP;
        if (d == AVATAR_DAY) {
            Optional<String> season = avatarCollectionService.rewardPreview(userId, date);
            if (season.isPresent()) {
                return new RewardDay(d, 0, xp, false, false, KIND_AVATAR,
                    season.get().isEmpty() ? null : season.get());
            }
        } else if (d == POWERUP_DAY && powerUpService.hasDrawablePowerUp(premium)) {
            return new RewardDay(d, 0, xp, false, false, KIND_POWERUP, null);
        } else if (d == HEART_DAY && !premium) {
            return new RewardDay(d, 0, xp, false, true, KIND_HEART, null);
        } else if (d == WEEKLY_DAY && weeklyVoucher) {
            return new RewardDay(d, coins, xp, true, false, KIND_VOUCHER, null);
        }
        return new RewardDay(d, coins, xp, false, false, KIND_COINS, null);
    }

    /** Curva de moedas do dia: dias 1–6 = base + (dia-1)·step; dia 7 = presente semanal. */
    private int coinsForDay(int day, int base, int weeklyCoins) {
        return day >= WEEKLY_DAY ? weeklyCoins : base + (day - 1) * DAILY_COIN_STEP;
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }
}
