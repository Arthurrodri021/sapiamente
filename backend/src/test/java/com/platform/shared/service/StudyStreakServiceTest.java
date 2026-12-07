package com.platform.shared.service;

import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudyStreakServiceTest {

    @Mock UserProgressRepository userProgressRepository;
    @Mock XpService xpService;
    @Mock ChallengeProgressService challengeProgressService;
    @InjectMocks StudyStreakService service;

    private final User user = User.builder().id(UUID.randomUUID()).email("ana@x.com").build();

    @Test
    void recordStudy_firstOfTheDay_savesAndUpdatesDailyStreakGoal() {
        UserProgress progress = UserProgress.builder().user(user).streakDays(3).build();
        when(userProgressRepository.findByUserId(user.getId())).thenReturn(Optional.of(progress));
        when(xpService.updateStreak(user, progress)).thenReturn(true);

        service.recordStudy(user);

        verify(userProgressRepository).save(progress);
        verify(challengeProgressService).reachedDailyStreak(user.getId(), 3);
    }

    @Test
    void recordStudy_alreadyCountedToday_doesNothing() {
        UserProgress progress = UserProgress.builder().user(user).build();
        when(userProgressRepository.findByUserId(user.getId())).thenReturn(Optional.of(progress));
        when(xpService.updateStreak(user, progress)).thenReturn(false);

        service.recordStudy(user);

        verify(userProgressRepository, never()).save(any());
        verify(challengeProgressService, never()).reachedDailyStreak(any(), anyInt());
    }
}
