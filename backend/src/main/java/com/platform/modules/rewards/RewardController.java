package com.platform.modules.rewards;

import com.platform.modules.rewards.dto.RewardCalendarResponse;
import com.platform.modules.rewards.dto.RewardClaimResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Calendário de recompensas por login (PD-4): estado do ciclo e coleta do prêmio do dia. */
@RestController
@RequestMapping("/api/rewards")
@RequiredArgsConstructor
@Tag(name = "Recompensas", description = "Calendário de presentes por login diário")
public class RewardController {

    private final RewardService rewardService;

    @GetMapping("/calendar")
    @Operation(summary = "Estado do calendário de recompensas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<RewardCalendarResponse> calendar(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(rewardService.getCalendar(userDetails.getUsername()));
    }

    @PostMapping("/claim")
    @Operation(summary = "Coleta o prêmio do dia", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<RewardClaimResponse> claim(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(rewardService.claim(userDetails.getUsername()));
    }
}
