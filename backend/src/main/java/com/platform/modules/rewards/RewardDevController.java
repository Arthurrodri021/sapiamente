package com.platform.modules.rewards;

import com.platform.modules.rewards.dto.RewardCalendarResponse;
import com.platform.modules.rewards.dto.RewardClaimResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * SÓ NO PERFIL {@code dev}: simula o calendário de recompensas numa data qualquer, para testar
 * localmente os prêmios de cada dia da semana (quarta = ícone, quinta = power-up) e os ícones
 * sazonais (ex.: {@code date=2026-12-02} = quarta de dezembro → ícone de Natal). Não existe em prod.
 */
@Profile("dev")
@RestController
@RequestMapping("/api/dev/rewards")
@RequiredArgsConstructor
public class RewardDevController {

    private final RewardService rewardService;

    @Transactional(readOnly = true)
    @GetMapping("/calendar")
    public ResponseEntity<RewardCalendarResponse> calendar(
        @AuthenticationPrincipal UserDetails user,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(rewardService.getCalendar(user.getUsername(), date));
    }

    @Transactional
    @PostMapping("/claim")
    public ResponseEntity<RewardClaimResponse> claim(
        @AuthenticationPrincipal UserDetails user,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(rewardService.claim(user.getUsername(), date));
    }
}
