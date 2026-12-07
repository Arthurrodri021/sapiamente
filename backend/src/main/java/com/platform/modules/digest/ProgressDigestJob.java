package com.platform.modules.digest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dispara o e-mail de evolução: toda segunda 8h (fuso BR) para quem escolheu WEEKLY, todo dia 1
 * do mês 8h (fuso BR) para quem escolheu MONTHLY.
 *
 * <p>Prod multi-instância: envolver com ShedLock para que só um nó execute (mesmo alerta do
 * HeartsRefillJob/LeagueResetJob). Hoje, single-instance, roda direto.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProgressDigestJob {

    private final ProgressDigestService progressDigestService;

    @Scheduled(cron = "0 0 8 * * MON", zone = "America/Sao_Paulo")
    public void sendWeekly() {
        int sent = progressDigestService.sendDigests("WEEKLY");
        log.info("event=progress_digest_job_ran frequency=WEEKLY sent={}", sent);
    }

    @Scheduled(cron = "0 0 8 1 * *", zone = "America/Sao_Paulo")
    public void sendMonthly() {
        int sent = progressDigestService.sendDigests("MONTHLY");
        log.info("event=progress_digest_job_ran frequency=MONTHLY sent={}", sent);
    }
}
