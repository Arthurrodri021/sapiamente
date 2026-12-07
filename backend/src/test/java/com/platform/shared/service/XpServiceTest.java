package com.platform.shared.service;

import com.platform.shared.entity.Achievement;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserAchievement;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.coins.CoinService;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.UserAchievementRepository;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class XpServiceTest {

    @Mock UserProgressRepository userProgressRepository;
    @Mock AchievementRepository achievementRepository;
    @Mock UserAchievementRepository userAchievementRepository;
    @Mock CoinService coinService;
    @Mock SettingsService settingsService;
    @Mock com.platform.modules.ranking.RankingService rankingService;
    @Mock com.platform.modules.league.LeagueService leagueService;
    @InjectMocks XpService xpService;

    private final UUID userId = UUID.randomUUID();
    private static final java.time.ZoneId BR = java.time.ZoneId.of("America/Sao_Paulo");

    @org.junit.jupiter.api.BeforeEach
    void stubZone() {
        when(settingsService.getZone()).thenReturn(BR);
    }

    private static LocalDate today() {
        return LocalDate.now(BR);
    }

    private User user() {
        return User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
    }

    private UserProgress progress(User user, int streakDays, LocalDate lastStudyDate) {
        return UserProgress.builder()
            .user(user).streakDays(streakDays).lastStudyDate(lastStudyDate)
            .build();
    }

    private Achievement achievement(int id, String code, int xpReward, boolean active) {
        Achievement a = new Achievement();
        a.setId(id);
        a.setCode(code);
        a.setName(code);
        a.setXpReward(xpReward);
        a.setActive(active);
        return a;
    }

    @ParameterizedTest
    @CsvSource({
        "0, 1",
        "799, 1",
        "800, 2",
        "2499, 2",
        "2500, 3",
        "5999, 3",
        "6000, 4",
        "11999, 4",
        "12000, 5",
        "24999, 5",
        "25000, 6",
        "90000, 6",
    })
    void calculateLevel_respectsThresholds(int totalXp, int expectedLevel) {
        assertThat(XpService.calculateLevel(totalXp)).isEqualTo(expectedLevel);
    }

    @ParameterizedTest
    @CsvSource({
        "0, 800",       // nível 1: faltam 800 para o nível 2
        "320, 480",
        "799, 1",
        "800, 1700",    // nível 2: próximo em 2500
        "2499, 1",
        "12000, 13000", // nível 5: próximo em 25000
        "24999, 1",
    })
    void xpToNextLevel_returnsRemainingXp(int totalXp, int expected) {
        assertThat(XpService.xpToNextLevel(totalXp)).isEqualTo(expected);
    }

    @Test
    void xpToNextLevel_atMaxLevel_isZero() {
        assertThat(XpService.xpToNextLevel(25000)).isZero();
        assertThat(XpService.xpToNextLevel(99999)).isZero();
    }

    @ParameterizedTest
    @CsvSource({
        "0, 800",       // degrau do nível 1: 0 → 800
        "799, 800",
        "800, 1700",    // degrau do nível 2: 800 → 2500
        "2500, 3500",   // degrau do nível 3: 2500 → 6000
        "6000, 6000",   // degrau do nível 4: 6000 → 12000
        "12000, 13000", // degrau do nível 5: 12000 → 25000
    })
    void levelThreshold_returnsCurrentStepSize(int totalXp, int expected) {
        assertThat(XpService.levelThreshold(totalXp)).isEqualTo(expected);
    }

    @Test
    void levelThreshold_atMaxLevel_isZero() {
        assertThat(XpService.levelThreshold(25000)).isZero();
        assertThat(XpService.levelThreshold(99999)).isZero();
    }

    @Test
    void xpWithinLevel_derivedFromHelpers_matchesProgressBarContract() {
        // xpInLevel = levelThreshold - xpToNextLevel (contrato usado pela topbar)
        int totalXp = 1000; // nível 2, 200 XP dentro do nível
        assertThat(XpService.levelThreshold(totalXp) - XpService.xpToNextLevel(totalXp)).isEqualTo(200);
    }

    // ---------- updateStreak ----------

    @Test
    void updateStreak_firstActivityEver_startsStreakAt1() {
        User user = user();
        UserProgress progress = progress(user, 0, null);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(1);
        assertThat(progress.getLastStudyDate()).isEqualTo(today());
    }

    @Test
    void updateStreak_consecutiveDay_increments() {
        User user = user();
        UserProgress progress = progress(user, 3, today().minusDays(1));
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(4);
        assertThat(progress.getLastStudyDate()).isEqualTo(today());
    }

    @Test
    void updateStreak_gapOfMoreThanOneDay_resetsTo1() {
        User user = user();
        UserProgress progress = progress(user, 10, today().minusDays(3));
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(1);
    }

    @Test
    void updateStreak_secondActivitySameDay_keepsStreakUnchanged() {
        User user = user();
        UserProgress progress = progress(user, 4, today());
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(4);
        assertThat(progress.getLastStudyDate()).isEqualTo(today());
    }

    @Test
    void updateStreak_reaching7Days_unlocksStreak7AchievementWithXpReward() {
        User user = user();
        UserProgress progress = progress(user, 6, today().minusDays(1));
        Achievement streak7 = achievement(1, "consistente", 50, true);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());
        when(achievementRepository.findByCode("consistente")).thenReturn(Optional.of(streak7));
        when(userAchievementRepository.existsById(any())).thenReturn(false);

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(7);
        assertThat(progress.getXp()).isEqualTo(50); // recompensa creditada
        verify(userAchievementRepository).save(any(UserAchievement.class));
    }

    @Test
    void updateStreak_milestoneAlreadyUnlocked_doesNotUnlockAgain() {
        User user = user();
        UserProgress progress = progress(user, 7, today().minusDays(1));
        Achievement streak7 = achievement(1, "consistente", 50, true);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of(1));
        when(achievementRepository.findByCode("consistente")).thenReturn(Optional.of(streak7));

        xpService.updateStreak(user, progress);

        assertThat(progress.getXp()).isZero();
        verify(userAchievementRepository, never()).save(any(UserAchievement.class));
    }

    // ---------- longestStreak ----------

    @Test
    void updateStreak_streakGrowing_updatesLongestStreak() {
        User user = user();
        UserProgress progress = progress(user, 4, today().minusDays(1));
        progress.setLongestStreak(4);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(5);
        assertThat(progress.getLongestStreak()).isEqualTo(5);
    }

    @Test
    void updateStreak_streakResets_longestStreakDoesNotRegress() {
        User user = user();
        UserProgress progress = progress(user, 10, today().minusDays(5));
        progress.setLongestStreak(10);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getStreakDays()).isEqualTo(1);   // streak resetou
        assertThat(progress.getLongestStreak()).isEqualTo(10); // recorde preservado
    }

    @Test
    void updateStreak_firstActivity_initializesLongestStreakAt1() {
        User user = user();
        UserProgress progress = progress(user, 0, null);
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        xpService.updateStreak(user, progress);

        assertThat(progress.getLongestStreak()).isEqualTo(1);
    }

    @Test
    void updateStreak_usesConfiguredZone_notServerZone() {
        // O servidor roda em UTC; o "dia" da ofensiva é o do fuso das configurações.
        java.time.ZoneId far = java.time.ZoneId.of("Pacific/Kiritimati"); // UTC+14
        when(settingsService.getZone()).thenReturn(far);
        User user = user();
        UserProgress progress = progress(user, 2, LocalDate.now(far).minusDays(1));
        when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());

        boolean changed = xpService.updateStreak(user, progress);

        assertThat(changed).isTrue();
        assertThat(progress.getStreakDays()).isEqualTo(3);
        assertThat(progress.getLastStudyDate()).isEqualTo(LocalDate.now(far));
    }

    @Test
    void updateStreak_sameDay_returnsFalseWithoutCheckingMilestones() {
        User user = user();
        UserProgress progress = progress(user, 4, today());

        assertThat(xpService.updateStreak(user, progress)).isFalse();
        verify(userAchievementRepository, never()).findAchievementIdsByUserId(any());
    }

    @Test
    void effectiveStreak_studiedYesterday_keepsStreak_beforeThat_breaks() {
        User user = user();
        assertThat(XpService.effectiveStreak(progress(user, 5, today()), today())).isEqualTo(5);
        assertThat(XpService.effectiveStreak(progress(user, 5, today().minusDays(1)), today())).isEqualTo(5);
        assertThat(XpService.effectiveStreak(progress(user, 5, today().minusDays(2)), today())).isZero();
        assertThat(XpService.effectiveStreak(progress(user, 5, null), today())).isZero();
    }

    // ---------- applyDailyLoginBonus ----------

    @Test
    void applyDailyLoginBonus_firstLoginOfTheDay_credits10Xp() {
        User user = user();
        UserProgress progress = progress(user, 0, null);

        boolean granted = xpService.applyDailyLoginBonus(user, progress);

        assertThat(granted).isTrue();
        assertThat(progress.getXp()).isEqualTo(XpService.DAILY_LOGIN_XP);
        assertThat(progress.getLastLoginBonusDate()).isEqualTo(today());
        verify(userProgressRepository).save(progress);
    }

    @Test
    void applyDailyLoginBonus_alreadyGrantedToday_isDenied() {
        User user = user();
        UserProgress progress = progress(user, 0, null);
        progress.setLastLoginBonusDate(today());

        boolean granted = xpService.applyDailyLoginBonus(user, progress);

        assertThat(granted).isFalse();
        assertThat(progress.getXp()).isZero();
        verify(userProgressRepository, never()).save(any());
    }

    // ---------- credit ----------

    @Test
    void credit_addsXpRecalculatesLevelAndPersists() {
        User user = user();
        UserProgress progress = progress(user, 0, null);
        progress.setXp(750);

        xpService.credit(progress, 100, "test");

        assertThat(progress.getXp()).isEqualTo(850);
        assertThat(progress.getLevel()).isEqualTo(2); // cruzou o limiar de 800
        verify(userProgressRepository).save(progress);
    }

    @Test
    void credit_neverLowersLevel_afterRebalance() {
        // Nível 5 conquistado na curva antiga (7.000 XP); na curva nova 8.000 XP dá nível 4.
        User user = user();
        UserProgress progress = progress(user, 0, null);
        progress.setXp(8000);
        progress.setLevel(5);

        xpService.credit(progress, 100, "test");

        assertThat(progress.getLevel()).isEqualTo(5); // nível gravado é piso
    }

    @Test
    void flooredLevel_progressBarNeverNegativeAndGrowsWithXp() {
        // Nível 5 no piso com 8.000 XP: próximo nível em 25.000; a barra conta desde 0 XP (8.000/25.000).
        assertThat(XpService.xpToNextLevel(8000, 5)).isEqualTo(17000);
        assertThat(XpService.levelThreshold(8000, 5)).isEqualTo(25000);
        assertThat(XpService.levelThreshold(8000, 5) - XpService.xpToNextLevel(8000, 5)).isEqualTo(8000);
        // Ganhou 500 XP: a barra anda 500.
        assertThat(XpService.levelThreshold(8500, 5) - XpService.xpToNextLevel(8500, 5)).isEqualTo(8500);
        // Ao alcançar 12.000 (início do nível 5 na curva nova), volta ao degrau normal 12.000→25.000.
        assertThat(XpService.levelThreshold(12000, 5)).isEqualTo(13000);
    }

    @Test
    void credit_zeroOrNegativeAmount_isIgnored() {
        User user = user();
        UserProgress progress = progress(user, 0, null);

        xpService.credit(progress, 0, "test");
        xpService.credit(progress, -10, "test");

        assertThat(progress.getXp()).isZero();
        verify(userProgressRepository, never()).save(any());
    }

    // ---------- unlockAchievement ----------

    @Test
    void unlockAchievement_unknownCode_returnsFalse() {
        when(achievementRepository.findByCode("ghost")).thenReturn(Optional.empty());

        User user = user();
        boolean unlocked = xpService.unlockAchievement(user, progress(user, 0, null), "ghost");

        assertThat(unlocked).isFalse();
    }

    @Test
    void unlockAchievement_inactiveAchievement_returnsFalse() {
        when(achievementRepository.findByCode("old")).thenReturn(Optional.of(achievement(9, "old", 100, false)));

        User user = user();
        boolean unlocked = xpService.unlockAchievement(user, progress(user, 0, null), "old");

        assertThat(unlocked).isFalse();
        verify(userAchievementRepository, never()).save(any(UserAchievement.class));
    }

    @Test
    void unlockAchievement_alreadyUnlocked_returnsFalseWithoutCreditingXp() {
        when(achievementRepository.findByCode("first_exam"))
            .thenReturn(Optional.of(achievement(2, "first_exam", 100, true)));
        when(userAchievementRepository.existsById(any())).thenReturn(true);

        User user = user();
        UserProgress progress = progress(user, 0, null);
        boolean unlocked = xpService.unlockAchievement(user, progress, "first_exam");

        assertThat(unlocked).isFalse();
        assertThat(progress.getXp()).isZero();
        verify(userAchievementRepository, never()).save(any(UserAchievement.class));
    }

    @Test
    void unlockAchievement_newAchievement_savesAndCreditsReward() {
        when(achievementRepository.findByCode("first_exam"))
            .thenReturn(Optional.of(achievement(2, "first_exam", 100, true)));
        when(userAchievementRepository.existsById(any())).thenReturn(false);

        User user = user();
        UserProgress progress = progress(user, 0, null);
        boolean unlocked = xpService.unlockAchievement(user, progress, "first_exam");

        assertThat(unlocked).isTrue();
        assertThat(progress.getXp()).isEqualTo(100);
        verify(userAchievementRepository).save(any(UserAchievement.class));
        verify(userProgressRepository).save(progress);
    }
}
