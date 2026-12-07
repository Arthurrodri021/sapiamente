package com.platform.modules.league;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Vira a semana das Ligas: toda segunda-feira 00:05 (fuso BR) reclassifica todas as divisões da
 * semana encerrada. O {@link LeagueService#closeWeek()} é idempotente (não reprocessa a mesma semana).
 *
 * <p>Prod multi-instância: envolver com ShedLock para que só um nó execute (mesmo alerta do
 * HeartsRefillJob). Hoje, single-instance, roda direto.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LeagueResetJob {

    private final LeagueService leagueService;

    @Scheduled(cron = "0 5 0 * * MON", zone = "America/Sao_Paulo")
    public void closeWeek() {
        int moved = leagueService.closeWeek();
        log.info("event=league_reset_job_ran moved={}", moved);
    }
}
