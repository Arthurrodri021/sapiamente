package com.platform.modules.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Marca como {@code EXPIRED} as assinaturas {@code ACTIVE} cuja validade já venceu
 * ({@code expiresAt} no passado).
 *
 * A reversão de plano já acontece no read-time (o {@code PlanResolverService} e
 * {@code getSubscriptionStatus}/admin ignoram assinaturas vencidas), então o acesso
 * premium cai assim que a data passa, independentemente deste job. Este job apenas
 * mantém o estado PERSISTIDO consistente — a linha deixa de ficar {@code ACTIVE}
 * eternamente no banco, o que melhora relatórios/dashboard e evita confusão em
 * consultas diretas.
 *
 * Roda a cada 1h (configurável por {@code platform.billing.expiry-job-ms}). Só toca em
 * {@code ACTIVE}; {@code PAST_DUE} (pagamento pendente) e {@code CANCELLED} ficam intactas.
 *
 * Prod multi-instância: envolver com ShedLock para um único nó executar (como o
 * {@code HeartsRefillJob}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionExpiryJob {

    private final SubscriptionRepository subscriptionRepository;

    @Scheduled(fixedDelayString = "${platform.billing.expiry-job-ms:3600000}")
    @Transactional
    public void expireDue() {
        int expired = subscriptionRepository.expireActiveSubscriptionsPast(Instant.now());
        if (expired > 0) {
            log.info("event=subscriptions_expired count={}", expired);
        }
    }
}
