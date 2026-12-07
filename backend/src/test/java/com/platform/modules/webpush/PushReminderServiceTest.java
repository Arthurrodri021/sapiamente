package com.platform.modules.webpush;

import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.webpush.dto.StreakAtRiskCandidate;
import com.platform.shared.hearts.HeartsRefilledEvent;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PushReminderServiceTest {

    static final ZoneId BR = ZoneId.of("America/Sao_Paulo");

    @Mock WebPushService webPushService;
    @Mock WebPushSubscriptionRepository subscriptionRepository;
    @Mock UserPreferencesRepository userPreferencesRepository;
    @Mock PlanResolverService planResolver;
    @Mock SettingsService settingsService;
    @InjectMocks PushReminderService service;

    final UUID optedIn = UUID.randomUUID();
    final UUID optedOut = UUID.randomUUID();
    final UUID noPrefsRow = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(settingsService.getZone()).thenReturn(BR);
        lenient().when(webPushService.isEnabled()).thenReturn(true);
        lenient().when(webPushService.send(any(), any(), any(), any(), any(), any())).thenReturn(true);
    }

    // ---------- "Já estudou hoje?" ----------

    @Test
    void streak_queriesYesterday_andRespectsNotifyStreak() {
        LocalDate today = LocalDate.now(BR);
        when(subscriptionRepository.findStreakAtRiskWithSubscription(today.minusDays(1))).thenReturn(List.of(
            new StreakAtRiskCandidate(optedIn, 5),
            new StreakAtRiskCandidate(optedOut, 9),
            new StreakAtRiskCandidate(noPrefsRow, 1)));
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of(
            UserPreferences.builder().userId(optedIn).notifyStreak(true).build(),
            UserPreferences.builder().userId(optedOut).notifyStreak(false).build()));

        int sent = service.sendStreakReminders();

        assertThat(sent).isEqualTo(2);
        verify(webPushService).send(eq(optedIn), eq(PushReminderService.TYPE_STREAK_AT_RISK), eq(today.toString()),
            any(), contains("5 dias"), eq("/dashboard"));
        verify(webPushService).send(eq(noPrefsRow), any(), any(), any(), contains("1 dia "), any());
        verify(webPushService, never()).send(eq(optedOut), any(), any(), any(), any(), any());
    }

    @Test
    void streak_disabled_doesNotQuery() {
        when(webPushService.isEnabled()).thenReturn(false);

        assertThat(service.sendStreakReminders()).isZero();
        verifyNoInteractions(subscriptionRepository);
    }

    // ---------- Desafio do Dia ----------

    @Test
    void dailyChallenge_respectsNotifyDailyChallenge_withDailyDedupKey() {
        LocalDate today = LocalDate.now(BR);
        when(subscriptionRepository.findSubscribedUserIdsWithoutFinishedDailyChallenge(today))
            .thenReturn(List.of(optedIn, optedOut, noPrefsRow));
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of(
            UserPreferences.builder().userId(optedIn).notifyDailyChallenge(true).build(),
            UserPreferences.builder().userId(optedOut).notifyDailyChallenge(false).build()));

        int sent = service.sendDailyChallengeReminders();

        assertThat(sent).isEqualTo(2);
        verify(webPushService).send(eq(optedIn), eq(PushReminderService.TYPE_DAILY_CHALLENGE), eq(today.toString()),
            any(), any(), eq("/desafios"));
        verify(webPushService, never()).send(eq(optedOut), any(), any(), any(), any(), any());
    }

    @Test
    void dailyChallenge_dedupedSendIsNotCounted() {
        LocalDate today = LocalDate.now(BR);
        when(subscriptionRepository.findSubscribedUserIdsWithoutFinishedDailyChallenge(today)).thenReturn(List.of(optedIn));
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of());
        when(webPushService.send(any(), any(), any(), any(), any(), any())).thenReturn(false);  // já enviado hoje

        assertThat(service.sendDailyChallengeReminders()).isZero();
    }

    // ---------- Corações recarregados ----------

    @Test
    void hearts_onlyFreeUsersWithPreferenceOn_dedupByWindow() {
        UUID premium = UUID.randomUUID();
        Instant window = Instant.parse("2026-11-02T15:00:00Z");
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of(
            UserPreferences.builder().userId(optedIn).notifyHearts(true).build(),
            UserPreferences.builder().userId(optedOut).notifyHearts(false).build()));
        when(planResolver.isPremium(optedIn)).thenReturn(false);
        when(planResolver.isPremium(premium)).thenReturn(true);

        int sent = service.sendHeartsRefilled(new HeartsRefilledEvent(List.of(
            new HeartsRefilledEvent.Refill(optedIn, window),
            new HeartsRefilledEvent.Refill(optedOut, window),
            new HeartsRefilledEvent.Refill(premium, window))));

        assertThat(sent).isEqualTo(1);
        verify(webPushService).send(eq(optedIn), eq(PushReminderService.TYPE_HEARTS_REFILLED),
            eq(String.valueOf(window.getEpochSecond())), any(), any(), eq("/trilha"));
        verify(webPushService, never()).send(eq(optedOut), any(), any(), any(), any(), any());
        verify(webPushService, never()).send(eq(premium), any(), any(), any(), any(), any());
    }

    @Test
    void hearts_disabled_isNoOp() {
        when(webPushService.isEnabled()).thenReturn(false);

        assertThat(service.sendHeartsRefilled(new HeartsRefilledEvent(
            List.of(new HeartsRefilledEvent.Refill(optedIn, Instant.now()))))).isZero();
        verifyNoInteractions(userPreferencesRepository, planResolver);
    }
}
