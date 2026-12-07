package com.platform.modules.examevents;

import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.webpush.WebPushService;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lembrete push "prova chegando": para cada prova ativa que o aluno marcou, avisa em marcos de
 * contagem regressiva ({@link #MILESTONES}: 30, 15, 7, 3, 1 dia e no dia). Respeita a preferência
 * {@code notify_exams}; dedup por (prova, marco) no {@code notification_log} — nunca repete.
 * Roda 1x por dia (default 9h, fuso BR); sem chaves VAPID é no-op.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamReminderService {

    public static final String TYPE_EXAM_COUNTDOWN = "EXAM_COUNTDOWN";
    static final Set<Long> MILESTONES = Set.of(30L, 15L, 7L, 3L, 1L, 0L);

    private final WebPushService webPushService;
    private final ExamEventRepository eventRepository;
    private final UserExamEventRepository userEventRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final SettingsService settingsService;

    @Scheduled(cron = "${platform.webpush.exam-reminder-cron:0 0 9 * * *}", zone = "America/Sao_Paulo")
    public void dailyRun() {
        int sent = sendExamReminders();
        log.info("event=push_reminder_job_ran job=exam_countdown sent={}", sent);
    }

    /** Envia os lembretes de hoje. Retorna quantos foram enviados. */
    public int sendExamReminders() {
        return sendExamReminders(LocalDate.now(settingsService.getZone()));
    }

    int sendExamReminders(LocalDate today) {
        if (!webPushService.isEnabled()) return 0;
        int sent = 0;
        for (ExamEvent event : eventRepository
                .findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(today)) {
            long days = ChronoUnit.DAYS.between(today, event.getEventDate());
            if (!MILESTONES.contains(days)) continue;

            List<UUID> students = userEventRepository.findByExamEventId(event.getId()).stream()
                .map(UserExamEvent::getUserId).toList();
            if (students.isEmpty()) continue;
            Map<UUID, UserPreferences> prefs = userPreferencesRepository.findAllById(students).stream()
                .collect(Collectors.toMap(UserPreferences::getUserId, Function.identity(), (a, b) -> a));

            for (UUID userId : students) {
                UserPreferences p = prefs.get(userId);
                if (p != null && !p.isNotifyExams()) continue; // sem linha = default ligado
                if (webPushService.send(userId, TYPE_EXAM_COUNTDOWN, event.getId() + ":" + days,
                        title(event, days), body(event, days), "/simulados")) {
                    sent++;
                }
            }
        }
        return sent;
    }

    static String title(ExamEvent event, long days) {
        if (days == 0) return "É hoje: " + event.getName();
        if (days == 1) return "É amanhã: " + event.getName();
        return "Faltam " + days + " dias para " + event.getName();
    }

    static String body(ExamEvent event, long days) {
        if (days == 0) return "Respira fundo e confia no que você estudou. Boa prova! 🍀";
        if (days == 1) return "Revise o essencial, separe os documentos e durma bem. Você consegue! 💪";
        if (days <= 7) return "Reta final! Um simulado hoje faz diferença. 📚";
        return "Cada dia de estudo conta. Bora treinar hoje? 🎯";
    }
}
