package com.platform.modules.examevents;

import com.platform.modules.examevents.dto.ExamEventDtos.AdminExamEvent;
import com.platform.modules.examevents.dto.ExamEventDtos.AdminExamEventRequest;
import com.platform.modules.examevents.dto.ExamEventDtos.StudentExamEvent;
import com.platform.modules.examevents.dto.ExamEventDtos.StudentExamEventsResponse;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Datas das provas: o admin cadastra; o aluno marca quais vai prestar. O aluno vê só as provas
 * ativas a partir de hoje (fuso das configurações), com a contagem de dias.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamEventService {

    static final String POPUP_COUNTDOWN = "COUNTDOWN";
    static final String POPUP_CHOOSE = "CHOOSE";
    /** "Agora não" sem provas escolhidas adia a pergunta por esses dias. */
    static final int SNOOZE_DAYS = 7;

    private final ExamEventRepository eventRepository;
    private final UserExamEventRepository userEventRepository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;
    private final ExamPopupStateRepository popupStateRepository;

    // ── Aluno ─────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public StudentExamEventsResponse listForStudent(String email) {
        return listForStudent(findUser(email).getId(), LocalDate.now(settingsService.getZone()));
    }

    StudentExamEventsResponse listForStudent(UUID userId, LocalDate today) {
        Set<UUID> mine = userEventRepository.findByUserId(userId).stream()
            .map(UserExamEvent::getExamEventId).collect(Collectors.toSet());
        List<StudentExamEvent> events = eventRepository
            .findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(today).stream()
            .map(e -> new StudentExamEvent(e.getId().toString(), e.getName(), e.getExamType(),
                e.getEventDate().toString(), e.getDetails(),
                ChronoUnit.DAYS.between(today, e.getEventDate()), mine.contains(e.getId())))
            .toList();
        boolean hasSelection = events.stream().anyMatch(StudentExamEvent::selected);
        return new StudentExamEventsResponse(events, hasSelection,
            popupFor(popupStateRepository.findById(userId), today, events.isEmpty(), hasSelection));
    }

    /** O que o popup mostra hoje: 1x por dia; sem provas escolhidas, respeita o "Agora não" (7 dias). */
    static String popupFor(Optional<ExamPopupState> state, LocalDate today, boolean noEvents, boolean hasSelection) {
        if (noEvents) return null;
        if (state.map(ExamPopupState::getLastSeenDate).filter(today::equals).isPresent()) return null;
        if (hasSelection) return POPUP_COUNTDOWN;
        boolean snoozed = state.map(ExamPopupState::getSnoozeUntil).filter(today::isBefore).isPresent();
        return snoozed ? null : POPUP_CHOOSE;
    }

    /**
     * O aluno fechou o popup: não mostra de novo hoje. Sem provas escolhidas, conta como "Agora não"
     * e adia a pergunta por {@value #SNOOZE_DAYS} dias. Guardado por usuário (não no navegador).
     */
    @Transactional
    public void dismissPopup(String email) {
        User user = findUser(email);
        LocalDate today = LocalDate.now(settingsService.getZone());
        ExamPopupState state = popupStateRepository.findById(user.getId())
            .orElseGet(() -> ExamPopupState.builder().userId(user.getId()).build());
        state.setLastSeenDate(today);
        if (userEventRepository.findByUserId(user.getId()).isEmpty()) {
            state.setSnoozeUntil(today.plusDays(SNOOZE_DAYS));
        }
        state.setUpdatedAt(Instant.now());
        popupStateRepository.save(state);
    }

    /** Substitui a lista de provas do aluno. Ids inexistentes/inativos são recusados (400). */
    @Transactional
    public StudentExamEventsResponse setMine(String email, List<String> ids) {
        User user = findUser(email);
        Set<UUID> wanted = new LinkedHashSet<>();
        for (String raw : ids) {
            try {
                wanted.add(UUID.fromString(raw));
            } catch (IllegalArgumentException | NullPointerException e) {
                throw BusinessException.badRequest("Prova inválida.");
            }
        }
        List<ExamEvent> found = eventRepository.findAllById(wanted);
        if (found.size() != wanted.size() || found.stream().anyMatch(e -> !e.isActive())) {
            throw BusinessException.badRequest("Prova inválida.");
        }
        userEventRepository.deleteByUserId(user.getId());
        userEventRepository.flush();
        wanted.forEach(id -> userEventRepository.save(
            UserExamEvent.builder().userId(user.getId()).examEventId(id).build()));
        log.info("event=exam_events_selected user_id={} count={}", user.getId(), wanted.size());
        return listForStudent(user.getId(), LocalDate.now(settingsService.getZone()));
    }

    // ── Admin ─────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AdminExamEvent> listAll() {
        return eventRepository.findAllByOrderByEventDateAscNameAsc().stream().map(this::toAdmin).toList();
    }

    @Transactional
    public AdminExamEvent create(AdminExamEventRequest req) {
        ExamEvent e = ExamEvent.builder().build();
        apply(e, req);
        return toAdmin(eventRepository.save(e));
    }

    @Transactional
    public AdminExamEvent update(UUID id, AdminExamEventRequest req) {
        ExamEvent e = eventRepository.findById(id).orElseThrow(() -> BusinessException.notFound("Prova"));
        apply(e, req);
        e.setUpdatedAt(Instant.now());
        return toAdmin(eventRepository.save(e));
    }

    @Transactional
    public void delete(UUID id) {
        if (!eventRepository.existsById(id)) throw BusinessException.notFound("Prova");
        eventRepository.deleteById(id); // escolhas dos alunos caem por ON DELETE CASCADE
    }

    private void apply(ExamEvent e, AdminExamEventRequest req) {
        e.setName(req.name().trim());
        e.setExamType(req.examType().trim().toUpperCase());
        e.setEventDate(req.date());
        e.setDetails(req.details() == null || req.details().isBlank() ? null : req.details().trim());
        e.setActive(req.active() == null || req.active());
    }

    private AdminExamEvent toAdmin(ExamEvent e) {
        return new AdminExamEvent(e.getId().toString(), e.getName(), e.getExamType(),
            e.getEventDate().toString(), e.getDetails(), e.isActive(),
            userEventRepository.countByExamEventId(e.getId()));
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }
}
