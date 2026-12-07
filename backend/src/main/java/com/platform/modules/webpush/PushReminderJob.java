package com.platform.modules.webpush;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Horários dos lembretes push (fuso BR). Ajustáveis por property sem recompilar:
 * <ul>
 *   <li>{@code platform.webpush.daily-challenge-cron} — default 12:00 (Desafio do Dia disponível);</li>
 *   <li>{@code platform.webpush.streak-reminder-cron} — default 19:00 ("Já estudou hoje?").</li>
 * </ul>
 * O lembrete de corações recarregados não tem horário: vem do evento do {@code HeartsRefillJob}.
 * Sem chaves VAPID os métodos retornam na hora (no-op).
 *
 * <p>Prod multi-instância: envolver com ShedLock (mesmo alerta do HeartsRefillJob/ProgressDigestJob);
 * o dedup diário do {@code notification_log} já evita a maior parte da duplicação.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushReminderJob {

    private final PushReminderService pushReminderService;

    @Scheduled(cron = "${platform.webpush.daily-challenge-cron:0 0 12 * * *}", zone = "America/Sao_Paulo")
    public void dailyChallenge() {
        int sent = pushReminderService.sendDailyChallengeReminders();
        log.info("event=push_reminder_job_ran job=daily_challenge sent={}", sent);
    }

    @Scheduled(cron = "${platform.webpush.streak-reminder-cron:0 0 19 * * *}", zone = "America/Sao_Paulo")
    public void streakAtRisk() {
        int sent = pushReminderService.sendStreakReminders();
        log.info("event=push_reminder_job_ran job=streak_at_risk sent={}", sent);
    }
}
