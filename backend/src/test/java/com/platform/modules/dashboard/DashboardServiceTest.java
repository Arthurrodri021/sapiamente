package com.platform.modules.dashboard;

import com.platform.config.RoletaConfig;
import com.platform.modules.dashboard.dto.DashboardResponse;
import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.UserAchievementRepository;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock ExamAttemptRepository examAttemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock AchievementRepository achievementRepository;
    @Mock UserAchievementRepository userAchievementRepository;
    @Mock com.platform.modules.roleta.RoletaService roletaService;
    @Mock PlanResolverService planResolverService;
    @Mock RoletaConfig roletaConfig;
    @Mock com.platform.modules.profile.UserPreferencesRepository userPreferencesRepository;
    @Mock com.platform.shared.settings.SettingsService settingsService;
    @InjectMocks DashboardService dashboardService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").build();

        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(examAttemptRepository.countByUserIdAndStatus(userId, "FINISHED")).thenReturn(2L);
        lenient().when(examAttemptRepository.findAveragePercentageByUserIdAndStatus(userId, "FINISHED")).thenReturn(75.0);
        lenient().when(examAttemptRepository.findTop5ByUserIdAndStatusOrderByFinishedAtDesc(userId, "FINISHED")).thenReturn(List.of());
        lenient().when(examAttemptRepository.findTop20ByUserIdAndStatusOrderByFinishedAtAsc(userId, "FINISHED")).thenReturn(List.of());
        lenient().when(attemptAnswerRepository.findSubjectsOrderedByAccuracy(eq(userId), any())).thenReturn(List.of());
        lenient().when(attemptAnswerRepository.findWeakSubjects(eq(userId), any())).thenReturn(List.of());
        lenient().when(attemptAnswerRepository.sumTimeSpentByUserId(userId)).thenReturn(0L);
        lenient().when(userAchievementRepository.findAchievementIdsByUserId(userId)).thenReturn(Set.of());
        lenient().when(achievementRepository.findByActiveTrueOrderByIdAsc()).thenReturn(List.of());
        lenient().when(roletaService.getTrilhas(anyString())).thenReturn(List.of());
        lenient().when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");
        lenient().when(roletaConfig.getMaxLives()).thenReturn(5);
        lenient().when(settingsService.getZone()).thenReturn(java.time.ZoneId.of("America/Sao_Paulo"));
    }

    @Test
    void getDashboard_exposesRealGamificationData() {
        UserProgress progress = UserProgress.builder()
            .user(user).xp(1000).level(2).streakDays(3).longestStreak(9).coins(42).lives(4)
            .build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("premium-monthly");
        when(attemptAnswerRepository.findAvgTimePerQuestionByUserId(userId)).thenReturn(86.44);
        when(attemptAnswerRepository.sumTimeSpentByUserId(userId)).thenReturn(7230L);

        DashboardResponse response = dashboardService.getDashboard("ana@x.com");

        DashboardResponse.UserInfo info = response.user();
        assertThat(info.plan()).isEqualTo("premium-monthly");
        assertThat(info.coins()).isEqualTo(42);
        assertThat(info.lives()).isEqualTo(4);
        assertThat(info.livesMax()).isEqualTo(5);
        assertThat(info.xpToNextLevel()).isEqualTo(1500);  // 2500 − 1000
        assertThat(info.levelThreshold()).isEqualTo(1700); // 2500 − 800
        assertThat(info.longestStreak()).isEqualTo(9);
        assertThat(response.summary().averageTimePerQuestionSeconds()).isEqualTo(86.4);
        assertThat(response.summary().totalStudySeconds()).isEqualTo(7230L);
    }

    @Test
    void getDashboard_withoutProgressOrAnswers_usesSafeDefaults() {
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(attemptAnswerRepository.findAvgTimePerQuestionByUserId(userId)).thenReturn(null);

        DashboardResponse response = dashboardService.getDashboard("ana@x.com");

        DashboardResponse.UserInfo info = response.user();
        assertThat(info.plan()).isEqualTo("free");
        assertThat(info.coins()).isZero();
        assertThat(info.lives()).isEqualTo(5);              // default da entidade
        assertThat(info.xpToNextLevel()).isEqualTo(800);    // nível 1, 0 XP
        assertThat(info.levelThreshold()).isEqualTo(800);
        assertThat(info.longestStreak()).isZero();
        assertThat(response.summary().averageTimePerQuestionSeconds()).isZero();
        assertThat(response.summary().totalStudySeconds()).isZero();
    }

    @Test
    void getDashboard_atMaxLevel_xpFieldsAreZero() {
        UserProgress progress = UserProgress.builder()
            .user(user).xp(15000).level(6)
            .build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(attemptAnswerRepository.findAvgTimePerQuestionByUserId(userId)).thenReturn(null);

        DashboardResponse response = dashboardService.getDashboard("ana@x.com");

        assertThat(response.user().xpToNextLevel()).isZero();
        assertThat(response.user().levelThreshold()).isZero();
    }

    @Test
    void getDashboard_unknownUser_throws() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> dashboardService.getDashboard("ghost@x.com"))
            .isInstanceOf(com.platform.shared.exception.BusinessException.class);
    }

    // ---------- getPerformanceHistory ----------

    private com.platform.modules.exams.entity.ExamAttempt finishedAttempt(double percentage, String finishedAtUtc) {
        return com.platform.modules.exams.entity.ExamAttempt.builder()
            .id(UUID.randomUUID())
            .userId(userId)
            .examTitle("Simulado")
            .status("FINISHED")
            .percentage(percentage)
            .finishedAt(finishedAtUtc != null ? java.time.Instant.parse(finishedAtUtc) : null)
            .build();
    }

    @Test
    void getPerformanceHistory_groupsAttemptsByBrazilianCalendarDayAndAverages() {
        when(examAttemptRepository.findByUserIdAndStatusOrderByFinishedAtAsc(userId, "FINISHED"))
            .thenReturn(List.of(
                finishedAttempt(60.0, "2026-06-01T15:00:00Z"),
                // 01:00Z do dia 02 ainda é dia 01 em America/Sao_Paulo (22:00)
                finishedAttempt(80.0, "2026-06-02T01:00:00Z"),
                finishedAttempt(50.0, "2026-06-02T15:00:00Z")
            ));

        var response = dashboardService.getPerformanceHistory("ana@x.com");

        assertThat(response.points()).hasSize(2);
        assertThat(response.points().get(0).attemptId()).isEqualTo("2026-06-01");
        assertThat(response.points().get(0).percentage()).isEqualTo(70.0); // média de 60 e 80
        assertThat(response.points().get(0).examTitle()).isEqualTo("2 simulados");
        assertThat(response.points().get(1).percentage()).isEqualTo(50.0);
        assertThat(response.points().get(1).examTitle()).isEqualTo("1 simulado");
        assertThat(response.averagePercentage()).isEqualTo(60.0); // média dos pontos diários
        assertThat(response.trend()).isEqualTo("STABLE");          // < 4 pontos
    }

    @Test
    void getPerformanceHistory_secondHalfBetterByMoreThan5_isImproving() {
        when(examAttemptRepository.findByUserIdAndStatusOrderByFinishedAtAsc(userId, "FINISHED"))
            .thenReturn(List.of(
                finishedAttempt(50.0, "2026-06-01T15:00:00Z"),
                finishedAttempt(50.0, "2026-06-02T15:00:00Z"),
                finishedAttempt(60.0, "2026-06-03T15:00:00Z"),
                finishedAttempt(60.0, "2026-06-04T15:00:00Z")
            ));

        var response = dashboardService.getPerformanceHistory("ana@x.com");

        assertThat(response.points()).hasSize(4);
        assertThat(response.trend()).isEqualTo("IMPROVING");
    }

    @Test
    void getPerformanceHistory_secondHalfWorseByMoreThan5_isDeclining() {
        when(examAttemptRepository.findByUserIdAndStatusOrderByFinishedAtAsc(userId, "FINISHED"))
            .thenReturn(List.of(
                finishedAttempt(70.0, "2026-06-01T15:00:00Z"),
                finishedAttempt(70.0, "2026-06-02T15:00:00Z"),
                finishedAttempt(60.0, "2026-06-03T15:00:00Z"),
                finishedAttempt(60.0, "2026-06-04T15:00:00Z")
            ));

        var response = dashboardService.getPerformanceHistory("ana@x.com");

        assertThat(response.trend()).isEqualTo("DECLINING");
    }

    @Test
    void getPerformanceHistory_noFinishedAttempts_returnsEmptySafeResponse() {
        when(examAttemptRepository.findByUserIdAndStatusOrderByFinishedAtAsc(userId, "FINISHED"))
            .thenReturn(List.of(
                finishedAttempt(99.0, null) // sem finishedAt: deve ser ignorada
            ));

        var response = dashboardService.getPerformanceHistory("ana@x.com");

        assertThat(response.points()).isEmpty();
        assertThat(response.averagePercentage()).isZero();
        assertThat(response.trend()).isEqualTo("STABLE");
    }
}
