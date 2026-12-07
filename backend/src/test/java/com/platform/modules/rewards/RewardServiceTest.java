package com.platform.modules.rewards;

import com.platform.modules.avatars.AvatarCollectionService;
import com.platform.modules.avatars.dto.AvatarPrize;
import com.platform.modules.powerup.PowerUpService;
import com.platform.modules.powerup.dto.PowerUpPrize;
import com.platform.modules.rewards.dto.RewardCalendarResponse;
import com.platform.modules.rewards.dto.RewardClaimResponse;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RewardServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock XpService xpService;
    @Mock CoinService coinService;
    @Mock HeartsService heartsService;
    @Mock PlanResolverService planResolver;
    @Mock com.platform.shared.settings.SettingsService settingsService;
    @Mock UserActivityDayRepository activityDayRepository;
    @Mock AvatarCollectionService avatarCollectionService;
    @Mock PowerUpService powerUpService;

    private RewardService rewardService;
    private final UUID userId = UUID.randomUUID();
    private User user;
    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");

    // Semana fixa: segunda 26/10/2026 … domingo 01/11/2026.
    private static final LocalDate MON = LocalDate.of(2026, 10, 26);
    private static final LocalDate TUE = MON.plusDays(1);
    private static final LocalDate WED = MON.plusDays(2);
    private static final LocalDate THU = MON.plusDays(3);
    private static final LocalDate FRI = MON.plusDays(4);
    private static final LocalDate SUN = MON.plusDays(6);

    @BeforeEach
    void setUp() {
        rewardService = new RewardService(userRepository, userProgressRepository, xpService,
            coinService, heartsService, planResolver, settingsService, activityDayRepository,
            avatarCollectionService, powerUpService);
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h")
            .createdAt(MON.minusDays(30).atStartOfDay(BR).toInstant()).build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(settingsService.getZone()).thenReturn(BR);
        // getInt devolve o default passado (base=10, semanal=60, voucher=1, mensal=200/1).
        lenient().when(settingsService.getInt(anyString(), anyInt())).thenAnswer(i -> i.getArgument(1));
        lenient().when(planResolver.isPremium(any())).thenReturn(false);
        // Por padrão a coleta do dia ainda não foi marcada (o UPDATE condicional casa 1 linha).
        lenient().when(activityDayRepository.markClaimed(eq(userId), any(), any())).thenReturn(1);
    }

    private UserProgress progress(LocalDate lastBonus, int dayIndex, int totalDays) {
        UserProgress p = UserProgress.builder().user(user).build();
        p.setLastLoginBonusDate(lastBonus);
        p.setRewardDayIndex(dayIndex);
        p.setRewardTotalDays(totalDays);
        return p;
    }

    private UserActivityDay activity(LocalDate day, boolean claimed) {
        return UserActivityDay.builder().userId(userId).activityDate(day)
            .rewardClaimedAt(claimed ? day.atTime(10, 0).atZone(BR).toInstant() : null).build();
    }

    @Test
    void claim_monday_grantsDay1() {
        UserProgress p = progress(null, 0, 0);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", MON);

        assertThat(r.claimed()).isTrue();
        assertThat(r.day()).isEqualTo(1);
        assertThat(r.coins()).isEqualTo(10);   // base
        assertThat(r.vouchers()).isZero();
        assertThat(r.totalDays()).isEqualTo(1);
        assertThat(p.getRewardDayIndex()).isEqualTo(1);
        assertThat(p.getLastLoginBonusDate()).isEqualTo(MON);
        verify(activityDayRepository).insertIfAbsent(userId, MON);
        verify(coinService).credit(eq(p), eq(10), eq(CoinService.TYPE_DAILY_LOGIN), anyString());
        verify(xpService).credit(eq(p), eq(XpService.DAILY_LOGIN_XP), anyString());
    }

    @Test
    void claim_isByWeekday_skippedDayDoesNotReset() {
        // Corrido: coletou segunda, pulou terça → quarta dá o prêmio de quarta (dia 3), sem reset.
        UserProgress p = progress(MON, 1, 1);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", WED);

        assertThat(r.day()).isEqualTo(3);
        assertThat(r.coins()).isEqualTo(20);   // 10 + 2*5
        assertThat(p.getRewardTotalDays()).isEqualTo(2);
    }

    @Test
    void claim_wednesday_grantsAvatarInsteadOfCoins() {
        UserProgress p = progress(TUE, 2, 2);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        AvatarPrize prize = new AvatarPrize("coruja-halloween", "Coruja Assombrada", "Halloween");
        when(avatarCollectionService.grantForReward(userId, WED)).thenReturn(Optional.of(prize));

        RewardClaimResponse r = rewardService.claim("ana@x.com", WED);

        assertThat(r.avatar()).isEqualTo(prize);
        assertThat(r.coins()).isZero();
        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
        verify(xpService).credit(eq(p), eq(XpService.DAILY_LOGIN_XP), anyString());
    }

    @Test
    void claim_wednesday_allAvatarsOwned_givesCoins() {
        UserProgress p = progress(TUE, 2, 2);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(avatarCollectionService.grantForReward(userId, WED)).thenReturn(Optional.empty());

        RewardClaimResponse r = rewardService.claim("ana@x.com", WED);

        assertThat(r.avatar()).isNull();
        assertThat(r.coins()).isEqualTo(20);
        verify(coinService).credit(eq(p), eq(20), eq(CoinService.TYPE_DAILY_LOGIN), anyString());
    }

    @Test
    void claim_thursday_grantsPowerUp() {
        UserProgress p = progress(WED, 3, 3);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        PowerUpPrize prize = new PowerUpPrize("SKIP", "Pular questão", "d", "fast_forward", "COMMON", 1);
        when(powerUpService.grantForReward(userId, false)).thenReturn(Optional.of(prize));

        RewardClaimResponse r = rewardService.claim("ana@x.com", THU);

        assertThat(r.day()).isEqualTo(4);
        assertThat(r.powerUp()).isEqualTo(prize);
        assertThat(r.coins()).isZero();
        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
    }

    @Test
    void claim_sameDay_isIdempotent() {
        UserProgress p = progress(WED, 3, 2);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", WED);

        assertThat(r.claimed()).isFalse();
        assertThat(r.coins()).isZero();
        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
        verify(userProgressRepository, never()).save(any());
    }

    @Test
    void claim_concurrentDoubleClick_secondIsIgnored() {
        // O 1º clique já marcou a linha do dia: o UPDATE condicional do 2º não casa nada.
        UserProgress p = progress(TUE, 2, 2);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(activityDayRepository.markClaimed(eq(userId), eq(WED), any())).thenReturn(0);

        RewardClaimResponse r = rewardService.claim("ana@x.com", WED);

        assertThat(r.claimed()).isFalse();
        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
    }

    @Test
    void claim_sunday_grantsVoucher() {
        UserProgress p = progress(null, 0, 3);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", SUN);

        assertThat(r.day()).isEqualTo(7);
        assertThat(r.coins()).isEqualTo(60);   // presente semanal
        assertThat(r.vouchers()).isEqualTo(1);
        assertThat(p.getFreeSimuladoVouchers()).isEqualTo(1);
    }

    @Test
    void claim_monthlyMilestone_grantsBonus() {
        // total 29 → após coletar no domingo, total 30 → marco mensal + presente semanal.
        UserProgress p = progress(null, 6, 29);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", SUN);

        assertThat(r.monthlyGift()).isTrue();
        assertThat(r.coins()).isEqualTo(60 + 200);       // semanal + mensal
        assertThat(r.vouchers()).isEqualTo(1 + 1);       // voucher semanal + mensal
        assertThat(p.getFreeSimuladoVouchers()).isEqualTo(2);
    }

    @Test
    void claim_friday_grantsHeartForFree() {
        UserProgress p = progress(null, 0, 4);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", FRI);

        assertThat(r.day()).isEqualTo(5);
        assertThat(r.hearts()).isEqualTo(1);
        assertThat(r.coins()).isZero();   // o coração substitui as moedas do dia
        verify(heartsService).addPurchased(eq(userId), eq(p), eq(1));
    }

    @Test
    void claim_friday_premiumGetsNoHeart() {
        when(planResolver.isPremium(userId)).thenReturn(true);
        UserProgress p = progress(null, 0, 4);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));

        RewardClaimResponse r = rewardService.claim("ana@x.com", FRI);

        assertThat(r.hearts()).isZero();
        assertThat(r.coins()).isEqualTo(30);   // Premium recebe as moedas do dia no lugar
        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
    }

    @Test
    void getCalendar_showsPrizeKindPerDay() {
        UserProgress p = progress(null, 0, 0);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(avatarCollectionService.rewardPreview(userId, WED)).thenReturn(Optional.of("Halloween"));
        when(powerUpService.hasDrawablePowerUp(false)).thenReturn(true);

        RewardCalendarResponse c = rewardService.getCalendar("ana@x.com", MON);

        assertThat(c.days()).extracting(RewardCalendarResponse.RewardDay::kind)
            .containsExactly("COINS", "COINS", "AVATAR", "POWERUP", "HEART", "COINS", "VOUCHER");
        assertThat(c.days().get(2).seasonLabel()).isEqualTo("Halloween");
        assertThat(c.days().get(2).coins()).isZero();
        assertThat(c.days().get(0).coins()).isEqualTo(10);
    }

    @Test
    void getCalendar_marksClaimedMissedAndTodayAvailable() {
        // Hoje é quarta: coletou segunda, não acessou terça.
        UserProgress p = progress(MON, 1, 10);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(activityDayRepository.findByUserIdAndActivityDateBetween(userId, MON, SUN))
            .thenReturn(List.of(activity(MON, true), activity(WED, false)));

        RewardCalendarResponse c = rewardService.getCalendar("ana@x.com", WED);

        assertThat(c.days()).hasSize(7);
        assertThat(c.todayDay()).isEqualTo(3);
        assertThat(c.claimedToday()).isFalse();
        assertThat(c.claimableToday()).isTrue();
        assertThat(c.daysToMonthlyGift()).isEqualTo(20); // 30 - (10 % 30)
        assertThat(c.days().get(6).voucherDay()).isTrue();  // domingo
        assertThat(c.days().get(4).heartDay()).isTrue();    // sexta
        assertThat(c.week()).extracting(RewardCalendarResponse.WeekDay::status).containsExactly(
            "CLAIMED", "MISSED", "AVAILABLE", "UPCOMING", "UPCOMING", "UPCOMING", "UPCOMING");
        assertThat(c.week().get(0).date()).isEqualTo("2026-10-26");
    }

    @Test
    void getCalendar_accessedWithoutClaiming_isNotClaimed() {
        UserProgress p = progress(null, 0, 0);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(activityDayRepository.findByUserIdAndActivityDateBetween(userId, MON, SUN))
            .thenReturn(List.of(activity(TUE, false)));

        RewardCalendarResponse c = rewardService.getCalendar("ana@x.com", WED);

        assertThat(c.week().get(1).status()).isEqualTo("NOT_CLAIMED");
    }

    @Test
    void getCalendar_todayClaimed_isClaimedAndNotClaimable() {
        UserProgress p = progress(WED, 3, 5);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(activityDayRepository.findByUserIdAndActivityDateBetween(userId, MON, SUN))
            .thenReturn(List.of(activity(WED, true)));

        RewardCalendarResponse c = rewardService.getCalendar("ana@x.com", WED);

        assertThat(c.claimedToday()).isTrue();
        assertThat(c.claimableToday()).isFalse();
        assertThat(c.week().get(2).status()).isEqualTo("CLAIMED");
    }

    @Test
    void getCalendar_daysBeforeSignup_areNone() {
        // Cadastrou na terça: segunda não conta como dia perdido.
        user.setCreatedAt(TUE.atTime(9, 0).atZone(BR).toInstant());
        UserProgress p = progress(null, 0, 0);
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(p));
        when(activityDayRepository.findByUserIdAndActivityDateBetween(userId, MON, SUN))
            .thenReturn(List.of(activity(TUE, true)));

        RewardCalendarResponse c = rewardService.getCalendar("ana@x.com", WED);

        assertThat(c.week().get(0).status()).isEqualTo("NONE");
        assertThat(c.week().get(1).status()).isEqualTo("CLAIMED");
    }

    @Test
    void weekDay_mondayIs1_sundayIs7() {
        assertThat(RewardService.weekDay(MON)).isEqualTo(1);
        assertThat(RewardService.weekDay(SUN)).isEqualTo(7);
    }
}
