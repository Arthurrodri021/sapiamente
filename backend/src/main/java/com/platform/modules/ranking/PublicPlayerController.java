package com.platform.modules.ranking;

import com.platform.modules.ranking.dto.PlayerCardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Cartão de jogador (hover no ranking) — público. */
@RestController
@RequestMapping("/api/public/players")
@RequiredArgsConstructor
@Tag(name = "Cartão de jogador", description = "Nome, rankings e conquistas de um usuário")
public class PublicPlayerController {

    private final PublicPlayerService publicPlayerService;

    @GetMapping("/{userId}")
    @Operation(summary = "Cartão de jogador por id")
    public ResponseEntity<PlayerCardResponse> card(@PathVariable UUID userId) {
        return ResponseEntity.ok(publicPlayerService.getCard(userId));
    }
}
