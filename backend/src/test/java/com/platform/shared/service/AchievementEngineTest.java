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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AchievementEngineTest {

    @Mock XpService xpService;
    @Mock ExamAttemptRepository examAttemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock RoletaSessionAnswerRepository roletaAnswerRepository;
    @Mock QuestionRepository questionRepository;
    @Mock TrailNodeRepository trailNodeRepository;
    @Mock UserTrailProgressRepository userTrailProgressRepository;
    @Mock AchievementRepository achievementRepository;
    @InjectMocks AchievementEngine engine;

    private final UUID userId = UUID.randomUUID();
    private User user;
    private UserProgress progress;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        progress = UserProgress.builder().user(user).level(1).build();
        // defaults "vazios" para as checagens comuns não dispararem por engano
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc()).thenReturn(List.of());
        when(userTrailProgressRepository.findByIdUserId(userId)).thenReturn(List.of());
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of());
        when(attemptAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId)).thenReturn(List.of());
        when(roletaAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId)).thenReturn(List.of());
    }

    @Test
    void simuladoEnem100_unlocksPerfectionAndEnemMedals() {
        when(examAttemptRepository.countByUserIdAndStatus(userId, "FINISHED")).thenReturn(1L);

        engine.onSimuladoFinished(user, progress, "ENEM", 100.0);

        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("perfeccionista"));
        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("precisao_95"));
        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("enem_2023_bronze"));
        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("enem_2024_ouro"));
    }

    @Test
    void thirdSimulado_unlocksDecolagem() {
        when(examAttemptRepository.countByUserIdAndStatus(userId, "FINISHED")).thenReturn(3L);

        engine.onSimuladoFinished(user, progress, "CUSTOM", 50.0);

        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("decolagem"));
        verify(xpService, never()).unlockAchievement(any(), any(), eq("perfeccionista"));
    }

    @Test
    void maxLevel_unlocksDiamante() {
        progress.setLevel(XpService.MAX_LEVEL);

        engine.onRoletaFinished(user, progress);

        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("diamante"));
    }

    @Test
    void incansavel_after1000Answers() {
        when(attemptAnswerRepository.countAnswersByUserId(userId)).thenReturn(600L);
        when(roletaAnswerRepository.countAnswersByUserId(userId)).thenReturn(400L);

        engine.onRoletaFinished(user, progress);

        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("incansavel"));
    }

    @Test
    void explorador_whenAllSubjectsAnswered() {
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Mat", "Hum"));
        when(attemptAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId)).thenReturn(List.of("Mat"));
        when(roletaAnswerRepository.findDistinctSubjectsAnsweredByUserId(userId)).thenReturn(List.of("Hum"));

        engine.onRoletaFinished(user, progress);

        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("explorador"));
    }

    @Test
    void roletaStreaks_unlockGenioAndAjuda() {
        engine.onRoletaAnswer(user, progress, 20, 0);
        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("genio"));

        engine.onRoletaAnswer(user, progress, 0, 5);
        verify(xpService).unlockAchievement(eq(user), eq(progress), eq("preciso_de_ajuda"));
    }
}
