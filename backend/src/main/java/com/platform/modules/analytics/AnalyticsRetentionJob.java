package com.platform.modules.analytics;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Retenção dos eventos de uso (LGPD: guardar só pelo tempo necessário). Roda todo dia às 4h30
 * (horário de Brasília) e apaga o que passou de {@code analytics.retention_days} (padrão 365).
 */
@Component
@RequiredArgsConstructor
public class AnalyticsRetentionJob {

    private final AnalyticsService analyticsService;

    @Scheduled(cron = "0 30 4 * * *", zone = "America/Sao_Paulo")
    public void purge() {
        analyticsService.purgeExpired();
    }
}
