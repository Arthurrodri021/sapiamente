package com.platform.modules.examevents;

import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.webpush.WebPushService;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExamReminderServiceTest {

    @Mock WebPushService webPushService;
    @Mock ExamEventRepository eventRepository;
    @Mock UserExamEventRepository userEventRepository;
    @Mock UserPreferencesRepository userPreferencesRepository;
    @Mock SettingsService settingsService;
    @InjectMocks ExamReminderService service;

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);

    private ExamEvent event(LocalDate date) {
        return ExamEvent.builder().id(UUID.randomUUID()).name("ENEM 2026 — 1º dia").examType("ENEM").eventDate(date).build();
    }

    @Test
    void sendsOnlyOnMilestones_withDedupKeyPerEventAndMilestone() {
        ExamEvent in7 = event(TODAY.plusDays(7));
        ExamEvent in5 = event(TODAY.plusDays(5)); // não é marco
        UUID ana = UUID.randomUUID();
        when(webPushService.isEnabled()).thenReturn(true);
        when(eventRepository.findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(TODAY))
            .thenReturn(List.of(in5, in7));
        when(userEventRepository.findByExamEventId(in7.getId()))
            .thenReturn(List.of(UserExamEvent.builder().userId(ana).examEventId(in7.getId()).build()));
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of());
        when(webPushService.send(eq(ana), eq(ExamReminderService.TYPE_EXAM_COUNTDOWN), eq(in7.getId() + ":7"),
            anyString(), anyString(), eq("/simulados"))).thenReturn(true);

        assertThat(service.sendExamReminders(TODAY)).isEqualTo(1);
        verify(userEventRepository, never()).findByExamEventId(in5.getId());
    }

    @Test
    void respectsNotifyExamsPreference() {
        ExamEvent tomorrow = event(TODAY.plusDays(1));
        UUID ana = UUID.randomUUID();
        UserPreferences off = UserPreferences.builder().userId(ana).notifyExams(false).build();
        when(webPushService.isEnabled()).thenReturn(true);
        when(eventRepository.findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(TODAY))
            .thenReturn(List.of(tomorrow));
        when(userEventRepository.findByExamEventId(tomorrow.getId()))
            .thenReturn(List.of(UserExamEvent.builder().userId(ana).examEventId(tomorrow.getId()).build()));
        when(userPreferencesRepository.findAllById(any())).thenReturn(List.of(off));

        assertThat(service.sendExamReminders(TODAY)).isZero();
        verify(webPushService, never()).send(any(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void noVapidKeys_isNoOp() {
        when(webPushService.isEnabled()).thenReturn(false);
        assertThat(service.sendExamReminders(TODAY)).isZero();
        verify(eventRepository, never()).findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(any());
    }

    @Test
    void messagesByDistance() {
        ExamEvent e = event(TODAY);
        assertThat(ExamReminderService.title(e, 0)).startsWith("É hoje");
        assertThat(ExamReminderService.title(e, 1)).startsWith("É amanhã");
        assertThat(ExamReminderService.title(e, 7)).isEqualTo("Faltam 7 dias para ENEM 2026 — 1º dia");
    }
}
