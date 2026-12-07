package com.platform.shared.hearts;

import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Reabastece os corações dos usuários cuja janela de recarga venceu.
 *
 * Roda a cada 60s e usa o intervalo/máximo atuais de app_settings — assim mudanças
 * de parâmetro em runtime valem para as próximas janelas. A leitura (HeartsService.status)
 * já reabastece de forma preguiçosa; este job só mantém o estado persistido consistente
 * para quem não está ativo (ex.: topbar mostrando corações cheios após o ciclo).
 *
 * Publica {@link HeartsRefilledEvent} com quem foi de fato reabastecido (estava abaixo do máximo) —
 * o lembrete push "Seus corações recarregaram" escuta esse evento após o commit.
 *
 * Prod multi-instância: envolver com ShedLock para um único nó executar.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartsRefillJob {

    private final UserProgressRepository progressRepository;
    private final SettingsService settingsService;
    private final ApplicationEventPublisher eventPublisher;

    @Scheduled(fixedDelayString = "${platform.hearts.refill-job-ms:60000}")
    @Transactional
    public void refillDue() {
        int max = settingsService.getInt(com.platform.shared.settings.SettingKeys.HEARTS_MAX, 5);
        List<UserProgress> due = progressRepository
            .findByHeartsResetAtIsNotNullAndHeartsResetAtLessThanEqual(Instant.now());
        if (due.isEmpty()) return;

        List<HeartsRefilledEvent.Refill> refilled = new ArrayList<>();
        for (UserProgress p : due) {
            // Recarga por tempo só reabastece ATÉ o máximo; nunca reduz saldo acima do
            // máximo (prêmios/compras acumulam acima de max).
            if (p.getLives() < max) {
                p.setLives(max);
                refilled.add(new HeartsRefilledEvent.Refill(p.getUser().getId(), p.getHeartsResetAt()));
            }
            p.setHeartsResetAt(null);
        }
        progressRepository.saveAll(due);
        log.info("event=hearts_refilled count={}", due.size());
        if (!refilled.isEmpty()) {
            // Entregue aos @TransactionalEventListener(AFTER_COMMIT) — só notifica se a recarga persistiu.
            eventPublisher.publishEvent(new HeartsRefilledEvent(refilled));
        }
    }
}
