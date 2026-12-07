package com.platform.modules.digest;

import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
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
class ProgressDigestServiceTest {

    @Mock ExamAttemptRepository examAttemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock UserPreferencesRepository userPreferencesRepository;
    @Mock UserRepository userRepository;
    @Mock EmailProvider emailProvider;

    private ProgressDigestService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ProgressDigestService(
            examAttemptRepository, attemptAnswerRepository, userPreferencesRepository, userRepository, emailProvider);
        lenient().when(examAttemptRepository.findDistinctUserIdsWithFinishedAttemptsSince(any()))
            .thenReturn(List.of(userId));
        lenient().when(examAttemptRepository.countByUserIdAndStatusAndFinishedAtAfter(eq(userId), eq("FINISHED"), any()))
            .thenReturn(3L);
        lenient().when(examAttemptRepository.findAveragePercentageByUserIdSince(eq(userId), any()))
            .thenReturn(72.5);
        lenient().when(attemptAnswerRepository.sumTimeSpentByUserIdSince(eq(userId), any()))
            .thenReturn(5400L);
        lenient().when(userRepository.findById(userId))
            .thenReturn(Optional.of(User.builder().id(userId).name("Ana").email("ana@x.com").status("ACTIVE").build()));
    }

    private UserPreferences prefsWith(boolean notifySimulados, String digestFrequency) {
        return UserPreferences.builder().userId(userId).notifySimulados(notifySimulados).digestFrequency(digestFrequency).build();
    }

    @Test
    void sendDigests_eligibleUser_sendsAndReturnsOne() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(true, "WEEKLY")));

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isEqualTo(1);
        verify(emailProvider).sendProgressDigest(
            eq("ana@x.com"), eq("Ana"), eq("na última semana"), eq(3), eq(72.5), eq(5400L));
    }

    @Test
    void sendDigests_notifySimuladosOff_skipsUser() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(false, "WEEKLY")));

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isZero();
        verify(emailProvider, never()).sendProgressDigest(anyString(), anyString(), anyString(), any(Integer.class), any(Double.class), any(Long.class));
    }

    @Test
    void sendDigests_differentFrequencyChosen_skipsUser() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(true, "MONTHLY")));

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isZero();
    }

    @Test
    void sendDigests_noPreferencesRow_defaultsToWeeklyAndEnabled() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isEqualTo(1);
    }

    @Test
    void sendDigests_noPreferencesRow_monthlyRunIsSkipped() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        int sent = service.sendDigests("MONTHLY");

        assertThat(sent).isZero();
    }

    @Test
    void sendDigests_inactiveUser_skips() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(true, "WEEKLY")));
        when(userRepository.findById(userId))
            .thenReturn(Optional.of(User.builder().id(userId).name("Ana").email("ana@x.com").status("INACTIVE").build()));

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isZero();
    }

    @Test
    void sendDigests_zeroCompletedInWindow_skips() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(true, "WEEKLY")));
        when(examAttemptRepository.countByUserIdAndStatusAndFinishedAtAfter(eq(userId), eq("FINISHED"), any()))
            .thenReturn(0L);

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isZero();
        verify(emailProvider, never()).sendProgressDigest(anyString(), anyString(), anyString(), any(Integer.class), any(Double.class), any(Long.class));
    }

    @Test
    void sendDigests_monthlyEligible_usesMonthlyLabel() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefsWith(true, "MONTHLY")));

        int sent = service.sendDigests("MONTHLY");

        assertThat(sent).isEqualTo(1);
        verify(emailProvider).sendProgressDigest(
            eq("ana@x.com"), eq("Ana"), eq("no último mês"), eq(3), eq(72.5), eq(5400L));
    }

    @Test
    void sendDigests_noCandidates_returnsZeroWithoutTouchingPreferences() {
        when(examAttemptRepository.findDistinctUserIdsWithFinishedAttemptsSince(any(Instant.class)))
            .thenReturn(List.of());

        int sent = service.sendDigests("WEEKLY");

        assertThat(sent).isZero();
        verify(userPreferencesRepository, never()).findById(any());
    }
}
