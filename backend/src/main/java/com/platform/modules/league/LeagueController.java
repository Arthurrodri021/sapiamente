package com.platform.modules.league;

import com.platform.modules.league.dto.LeagueResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/league")
@RequiredArgsConstructor
@Tag(name = "League", description = "Ligas semanais (divisões com promoção/rebaixamento)")
public class LeagueController {

    private final LeagueService leagueService;

    @GetMapping("/me")
    @Operation(summary = "Minha liga na semana atual (divisão + placar + resultado do último fechamento)")
    public ResponseEntity<LeagueResponse> me(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(leagueService.getMyLeague(user.getUsername()));
    }
}
