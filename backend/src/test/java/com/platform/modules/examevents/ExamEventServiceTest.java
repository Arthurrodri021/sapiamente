package com.platform.modules.examevents;

import com.platform.modules.examevents.dto.ExamEventDtos.AdminExamEventRequest;
import com.platform.modules.examevents.dto.ExamEventDtos.StudentExamEventsResponse;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExamEventServiceTest {

    @Mock ExamEventRepository eventRepository;
    @Mock UserExamEventRepository userEventRepository;
    @Mock UserRepository userRepository;
    @Mock SettingsService settingsService;
    @Mock ExamPopupStateRepository popupStateRepository;
    @InjectMocks ExamEventService service;

    private final UUID userId = UUID.randomUUID();
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 2);

    @BeforeEach
    void setUp() {
        User user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(settingsService.getZone()).thenReturn(ZoneId.of("America/Sao_Paulo"));
    }

    private ExamEvent event(String name, LocalDate date) {
        return ExamEvent.builder().id(UUID.randomUUID()).name(name).examType("ENEM").eventDate(date).build();
    }

    @Test
    void listForStudent_countsDaysAndMarksSelected() {
        ExamEvent d1 = event("ENEM — 1º dia", LocalDate.of(2026, 11, 8));
        ExamEvent d2 = event("ENEM — 2º dia", LocalDate.of(2026, 11, 15));
        when(eventRepository.findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(TODAY))
            .thenReturn(List.of(d1, d2));
        when(userEventRepository.findByUserId(userId))
            .thenReturn(List.of(UserExamEvent.builder().userId(userId).examEventId(d2.getId()).build()));

        StudentExamEventsResponse r = service.listForStudent(userId, TODAY);

        assertThat(r.hasSelection()).isTrue();
        assertThat(r.events()).extracting(e -> e.daysUntil()).containsExactly(6L, 13L);
        assertThat(r.events()).extracting(e -> e.selected()).containsExactly(false, true);
        assertThat(r.popup()).isEqualTo("COUNTDOWN");
    }

    @Test
    void listForStudent_noSelection() {
        when(eventRepository.findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(TODAY))
            .thenReturn(List.of(event("ENEM", LocalDate.of(2026, 11, 8))));
        when(userEventRepository.findByUserId(userId)).thenReturn(List.of());

        assertThat(service.listForStudent(userId, TODAY).hasSelection()).isFalse();
    }

    @Test
    void setMine_replacesSelection() {
        ExamEvent d1 = event("ENEM", LocalDate.of(2026, 11, 8));
        when(eventRepository.findAllById(any())).thenReturn(List.of(d1));

        service.setMine("ana@x.com", List.of(d1.getId().toString()));

        verify(userEventRepository).deleteByUserId(userId);
        ArgumentCaptor<UserExamEvent> saved = ArgumentCaptor.forClass(UserExamEvent.class);
        verify(userEventRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getExamEventId()).isEqualTo(d1.getId());
    }

    @Test
    void setMine_unknownOrInactiveId_isRejected() {
        ExamEvent inactive = event("Antiga", LocalDate.of(2026, 11, 8));
        inactive.setActive(false);
        when(eventRepository.findAllById(any())).thenReturn(List.of(inactive));

        assertThatThrownBy(() -> service.setMine("ana@x.com", List.of(inactive.getId().toString())))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> service.setMine("ana@x.com", List.of("nao-e-uuid")))
            .isInstanceOf(BusinessException.class);
        verify(userEventRepository, never()).deleteByUserId(any());
    }

    @Test
    void create_normalizesTypeAndDefaultsActive() {
        when(eventRepository.save(any())).thenAnswer(inv -> {
            ExamEvent e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });

        var r = service.create(new AdminExamEventRequest(" FUVEST 2027 ", "fuvest", LocalDate.of(2026, 12, 6), " ", null));

        assertThat(r.name()).isEqualTo("FUVEST 2027");
        assertThat(r.examType()).isEqualTo("FUVEST");
        assertThat(r.details()).isNull();
        assertThat(r.active()).isTrue();
    }

    // ---------- popup (por usuário, no banco) ----------

    private Optional<ExamPopupState> state(LocalDate seen, LocalDate snooze) {
        return Optional.of(ExamPopupState.builder().userId(userId).lastSeenDate(seen).snoozeUntil(snooze).build());
    }

    @Test
    void popupFor_onceADay_countdownOrChoose_respectsSnooze() {
        assertThat(ExamEventService.popupFor(Optional.empty(), TODAY, false, false)).isEqualTo("CHOOSE");
        assertThat(ExamEventService.popupFor(Optional.empty(), TODAY, false, true)).isEqualTo("COUNTDOWN");
        // já viu hoje → nada
        assertThat(ExamEventService.popupFor(state(TODAY, null), TODAY, false, true)).isNull();
        // viu ontem → volta hoje
        assertThat(ExamEventService.popupFor(state(TODAY.minusDays(1), null), TODAY, false, true)).isEqualTo("COUNTDOWN");
        // "Agora não" adiou até depois de hoje → não pergunta
        assertThat(ExamEventService.popupFor(state(TODAY.minusDays(1), TODAY.plusDays(3)), TODAY, false, false)).isNull();
        // adiamento venceu → pergunta de novo
        assertThat(ExamEventService.popupFor(state(TODAY.minusDays(7), TODAY), TODAY, false, false)).isEqualTo("CHOOSE");
        // sem provas cadastradas → nada
        assertThat(ExamEventService.popupFor(Optional.empty(), TODAY, true, false)).isNull();
    }

    @Test
    void dismissPopup_withoutSelection_marksSeenAndSnoozes7Days() {
        when(popupStateRepository.findById(userId)).thenReturn(Optional.empty());
        when(userEventRepository.findByUserId(userId)).thenReturn(List.of());

        service.dismissPopup("ana@x.com");

        ArgumentCaptor<ExamPopupState> saved = ArgumentCaptor.forClass(ExamPopupState.class);
        verify(popupStateRepository).save(saved.capture());
        LocalDate today = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        assertThat(saved.getValue().getLastSeenDate()).isEqualTo(today);
        assertThat(saved.getValue().getSnoozeUntil()).isEqualTo(today.plusDays(7));
    }

    @Test
    void dismissPopup_withSelection_onlyMarksSeen() {
        when(popupStateRepository.findById(userId)).thenReturn(Optional.empty());
        when(userEventRepository.findByUserId(userId))
            .thenReturn(List.of(UserExamEvent.builder().userId(userId).examEventId(UUID.randomUUID()).build()));

        service.dismissPopup("ana@x.com");

        ArgumentCaptor<ExamPopupState> saved = ArgumentCaptor.forClass(ExamPopupState.class);
        verify(popupStateRepository).save(saved.capture());
        assertThat(saved.getValue().getSnoozeUntil()).isNull();
    }
}
