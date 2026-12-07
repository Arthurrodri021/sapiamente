package com.platform.modules.billing;

import com.platform.config.GooglePlayConfig;
import com.platform.modules.billing.entity.GooglePlayPurchase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Rede de segurança das renovações do Google Play. A renovação normalmente chega pela
 * notificação em tempo real; se ela se perder, o {@code SubscriptionExpiryJob} expiraria um
 * assinante que pagou. Este job re-consulta na API as compras que vencem na próxima hora ou
 * venceram nos últimos 2 dias e atualiza a validade.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GooglePlayRenewalJob {

    private final GooglePlayConfig config;
    private final GooglePlayPurchaseRepository purchaseRepository;
    private final GooglePlayBillingService googlePlayBillingService;

    @Scheduled(fixedDelayString = "${platform.google-play.renewal-job-ms:1800000}", initialDelay = 120000)
    public void resyncExpiring() {
        if (!config.isEnabled()) {
            return;
        }
        Instant now = Instant.now();
        var due = purchaseRepository.findExpiringBetween(now.minus(Duration.ofDays(2)), now.plus(Duration.ofHours(1)));
        for (GooglePlayPurchase purchase : due) {
            try {
                googlePlayBillingService.resync(purchase.getPurchaseToken());
            } catch (Exception e) {
                log.warn("event=google_play_renewal_resync_failed purchaseId={} error={}",
                    purchase.getId(), e.getClass().getSimpleName());
            }
        }
        if (!due.isEmpty()) {
            log.info("event=google_play_renewal_resync count={}", due.size());
        }
    }
}
