package com.platform.modules.ranking;

import com.platform.modules.ranking.dto.LeaderboardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Placares das dinâmicas de desafios (Diário, Sobrevivência, Maratona). Público — um visitante
 * sem login pode ver o placar (sem a linha "você", já que não pontuou em nada); participar das
 * dinâmicas que alimentam o ranking continua exigindo conta.
 */
@RestController
@RequestMapping("/api/ranking")
@RequiredArgsConstructor
@Tag(name = "Ranking", description = "Placares das dinâmicas de desafios")
public class RankingController {

    private final RankingService rankingService;

    @GetMapping("/{board}")
    @Operation(summary = "Placar de um board/ciclo (público; autenticado ganha a linha \"você\")")
    public ResponseEntity<LeaderboardResponse> leaderboard(
        @PathVariable String board,
        @RequestParam(defaultValue = "WEEKLY") RankingPeriod period,
        @RequestParam(defaultValue = "20") int limit,
        @AuthenticationPrincipal UserDetails user
    ) {
        return ResponseEntity.ok(rankingService.leaderboard(board, period, limit,
            user != null ? user.getUsername() : null));
    }
}
