package com.platform.modules.webpush;

import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.webpush.dto.StreakAtRiskCandidate;
import com.platform.shared.hearts.HeartsRefilledEvent;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Lembretes push de engajamento. Cada lembrete:
 * <ol>
 *   <li>só considera usuários com assinatura de push (não varre a base inteira);</li>
 *   <li>respeita a preferência do usuário (sem linha em user_preferences = default ligado);</li>
 *   <li>usa dedup diário/por janela via {@link WebPushService#send} ({@code notification_log}).</li>
 * </ol>
 * Disparo: {@link PushReminderJob} (horários) e o evento {@link HeartsRefilledEvent}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushReminderService {

    public static final String TYPE_STREAK_AT_RISK = "STREAK_AT_RISK";
    public static final String TYPE_HEARTS_REFILLED = "HEARTS_REFILLED";
    public static final String TYPE_DAILY_CHALLENGE = "DAILY_CHALLENGE";

    private final WebPushService webPushService;
    private final WebPushSubscriptionRepository subscriptionRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final PlanResolverService planResolver;
    private final SettingsService settingsService;

    /** "Já estudou hoje?" — ofensiva > 0, último estudo ontem. Retorna quantos foram notificados. */
    public int sendStreakReminders() {
        if (!webPushService.isEnabled()) return 0;
        LocalDate today = today();
        List<StreakAtRiskCandidate> candidates = subscriptionRepository.findStreakAtRiskWithSubscription(today.minusDays(1));
        Map<UUID, UserPreferences> prefs = loadPrefs(candidates.stream().map(StreakAtRiskCandidate::userId).toList());

        int sent = 0;
        for (StreakAtRiskCandidate c : candidates) {
            if (!allows(prefs.get(c.userId()), UserPreferences::isNotifyStreak)) continue;
            String days = c.streakDays() == 1 ? "1 dia" : c.streakDays() + " dias";
            if (webPushService.send(c.userId(), TYPE_STREAK_AT_RISK, today.toString(),
                    "Já estudou hoje?",
                    "Sua ofensiva de " + days + " está em risco 🔥 Uma questão já garante o dia.",
                    "/dashboard")) {
                sent++;
            }
        }
        log.info("event=push_streak_reminders candidates={} sent={}", candidates.size(), sent);
        return sent;
    }

    /** "Desafio do Dia disponível" — quem tem push e ainda não concluiu o desafio de hoje. */
    public int sendDailyChallengeReminders() {
        if (!webPushService.isEnabled()) return 0;
        LocalDate today = today();
        List<UUID> candidates = subscriptionRepository.findSubscribedUserIdsWithoutFinishedDailyChallenge(today);
        Map<UUID, UserPreferences> prefs = loadPrefs(candidates);

        int sent = 0;
        for (UUID userId : candidates) {
            if (!allows(prefs.get(userId), UserPreferences::isNotifyDailyChallenge)) continue;
            if (webPushService.send(userId, TYPE_DAILY_CHALLENGE, today.toString(),
                    "Desafio do Dia liberado",
                    "O Desafio do Dia está esperando você 🎯",
                    "/desafios")) {
                sent++;
            }
        }
        log.info("event=push_daily_challenge_reminders candidates={} sent={}", candidates.size(), sent);
        return sent;
    }

    /**
     * "Seus corações recarregaram" — só Free (Premium tem corações ilimitados). Roda após o commit
     * da recarga, fora da transação do job ({@code NOT_SUPPORTED}): cada escrita do envio
     * (log de dedup, limpeza de assinatura) commita sozinha.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onHeartsRefilled(HeartsRefilledEvent event) {
        sendHeartsRefilled(event);
    }

    /** Lógica do lembrete de corações, separada do listener para teste/uso direto. Retorna quantos enviou. */
    public int sendHeartsRefilled(HeartsRefilledEvent event) {
        if (!webPushService.isEnabled() || event.refills().isEmpty()) return 0;
        Map<UUID, UserPreferences> prefs = loadPrefs(
            event.refills().stream().map(HeartsRefilledEvent.Refill::userId).toList());

        int sent = 0;
        for (HeartsRefilledEvent.Refill refill : event.refills()) {
            UUID userId = refill.userId();
            if (!allows(prefs.get(userId), UserPreferences::isNotifyHearts)) continue;
            if (planResolver.isPremium(userId)) continue;
            // Dedup pela janela de recarga: a mesma recarga nunca gera dois avisos.
            String dedupKey = refill.windowEndedAt() == null ? null : String.valueOf(refill.windowEndedAt().getEpochSecond());
            if (webPushService.send(userId, TYPE_HEARTS_REFILLED, dedupKey,
                    "Corações cheios!",
                    "Seus corações recarregaram ❤️ Bora continuar a trilha?",
                    "/trilha")) {
                sent++;
            }
        }
        return sent;
    }

    private Map<UUID, UserPreferences> loadPrefs(Collection<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        return userPreferencesRepository.findAllById(userIds).stream()
            .collect(Collectors.toMap(UserPreferences::getUserId, p -> p, (a, b) -> a));
    }

    /** Sem linha de preferências = defaults (todas as notificações ligadas). */
    private static boolean allows(UserPreferences prefs, Predicate<UserPreferences> flag) {
        return prefs == null || flag.test(prefs);
    }

    private LocalDate today() {
        return LocalDate.now(settingsService.getZone());
    }
}
