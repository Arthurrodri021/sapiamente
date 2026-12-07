package com.platform.modules.challenges;

import com.platform.modules.challenges.entity.Challenge;
import com.platform.modules.challenges.entity.UserChallenge;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChallengeProgressServiceTest {

    @Mock ChallengeRepository challengeRepository;
    @Mock UserChallengeRepository userChallengeRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock XpService xpService;
    @Mock CoinService coinService;
    @Mock SettingsService settingsService;

    private ChallengeProgressService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ChallengeProgressService(challengeRepository, userChallengeRepository,
            userProgressRepository, xpService, coinService, settingsService);
        lenient().when(settingsService.getZone()).thenReturn(ZoneId.of("America/Sao_Paulo"));
    }

    private Challenge challenge(String goalType, int target, int xp, int coins) {
        return Challenge.builder().id(UUID.randomUUID()).code("META").title("Meta")
            .scope(Challenge.SCOPE_DAILY).goalType(goalType).goalTarget(target)
            .rewardXp(xp).rewardCoins(coins).active(true).build();
    }

    @Test
    void answeredQuestion_incrementsProgress_notYetComplete() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 3, 50, 20);
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));
        when(userChallengeRepository.findByUserIdAndChallengeIdAndCycle(eq(userId), eq(c.getId()), anyString()))
            .thenReturn(Optional.empty());

        service.answeredQuestion(userId);

        ArgumentCaptor<UserChallenge> cap = ArgumentCaptor.forClass(UserChallenge.class);
        verify(userChallengeRepository).save(cap.capture());
        assertThat(cap.getValue().getProgress()).isEqualTo(1);
        assertThat(cap.getValue().getCompletedAt()).isNull();
        verify(xpService, never()).credit(any(), org.mockito.ArgumentMatchers.anyInt(), anyString());
    }

    @Test
    void answeredQuestion_completes_creditsRewardOnce() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 1, 50, 20);
        UserProgress progress = UserProgress.builder().build();
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));
        when(userChallengeRepository.findByUserIdAndChallengeIdAndCycle(eq(userId), eq(c.getId()), anyString()))
            .thenReturn(Optional.empty());
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));

        service.answeredQuestion(userId);

        ArgumentCaptor<UserChallenge> cap = ArgumentCaptor.forClass(UserChallenge.class);
        verify(userChallengeRepository).save(cap.capture());
        assertThat(cap.getValue().getCompletedAt()).isNotNull();
        verify(xpService).credit(eq(progress), eq(50), anyString());
        verify(coinService).credit(eq(progress), eq(20), eq(CoinService.TYPE_CHALLENGE_REWARD), eq("META"));
    }

    @Test
    void alreadyCompleted_noProgressNoDoubleReward() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 1, 50, 20);
        UserChallenge done = UserChallenge.builder().userId(userId).challengeId(c.getId())
            .cycle("2026-07-16").progress(1).completedAt(Instant.now()).build();
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));
        when(userChallengeRepository.findByUserIdAndChallengeIdAndCycle(eq(userId), eq(c.getId()), anyString()))
            .thenReturn(Optional.of(done));

        service.answeredQuestion(userId);

        verify(userChallengeRepository, never()).save(any());
        verify(xpService, never()).credit(any(), org.mockito.ArgumentMatchers.anyInt(), anyString());
    }

    @Test
    void reachedCorrectStreak_usesMaxNotSum() {
        Challenge c = challenge(Challenge.GOAL_CORRECT_STREAK, 10, 100, 0);
        UserChallenge existing = UserChallenge.builder().userId(userId).challengeId(c.getId())
            .cycle("2026-07-16").progress(5).build();
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_CORRECT_STREAK), any()))
            .thenReturn(List.of(c));
        when(userChallengeRepository.findByUserIdAndChallengeIdAndCycle(eq(userId), eq(c.getId()), anyString()))
            .thenReturn(Optional.of(existing));

        service.reachedCorrectStreak(userId, 8);

        ArgumentCaptor<UserChallenge> cap = ArgumentCaptor.forClass(UserChallenge.class);
        verify(userChallengeRepository).save(cap.capture());
        assertThat(cap.getValue().getProgress()).isEqualTo(8); // max(5,8), não 13
        assertThat(cap.getValue().getCompletedAt()).isNull();
    }

    @Test
    void contentFilter_matchingSubject_progresses() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 3, 50, 20);
        c.setContentFilter("Matemática");
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));
        when(userChallengeRepository.findByUserIdAndChallengeIdAndCycle(eq(userId), eq(c.getId()), anyString()))
            .thenReturn(Optional.empty());

        service.answeredQuestion(userId, "matemática"); // casa ignorando caixa

        ArgumentCaptor<UserChallenge> cap = ArgumentCaptor.forClass(UserChallenge.class);
        verify(userChallengeRepository).save(cap.capture());
        assertThat(cap.getValue().getProgress()).isEqualTo(1);
    }

    @Test
    void contentFilter_otherSubject_doesNotProgress() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 3, 50, 20);
        c.setContentFilter("Matemática");
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));

        service.answeredQuestion(userId, "Biologia"); // disciplina diferente

        verify(userChallengeRepository, never()).save(any());
    }

    @Test
    void contentFilter_eventWithoutSubject_doesNotProgressFilteredChallenge() {
        Challenge c = challenge(Challenge.GOAL_ANSWER_QUESTIONS, 3, 50, 20);
        c.setContentFilter("Matemática");
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_ANSWER_QUESTIONS), any()))
            .thenReturn(List.of(c));

        service.answeredQuestion(userId); // sem subject → não casa um desafio filtrado

        verify(userChallengeRepository, never()).save(any());
    }

    @Test
    void noActiveChallenges_isNoOp() {
        when(challengeRepository.findActiveValidByGoalType(eq(Challenge.GOAL_FINISH_SIMULADO), any()))
            .thenReturn(List.of());

        service.finishedSimulado(userId);

        verify(userChallengeRepository, never()).save(any());
    }
}
