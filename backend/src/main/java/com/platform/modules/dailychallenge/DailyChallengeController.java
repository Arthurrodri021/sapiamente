package com.platform.modules.dailychallenge;

import com.platform.modules.dailychallenge.dto.DailyChallengeResponse;
import com.platform.modules.dailychallenge.dto.DailyChallengeReviewResponse;
import com.platform.modules.dailychallenge.dto.SubmitDailyChallengeRequest;
import com.platform.shared.security.EncryptedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dinâmica 1 — Desafios Diários Limitados. */
@RestController
@RequestMapping("/api/daily-challenge")
@RequiredArgsConstructor
@Tag(name = "Desafio Diário", description = "Dinâmica 1: bloco fixo de questões por dia + ranking")
public class DailyChallengeController {

    private final DailyChallengeService dailyChallengeService;

    @GetMapping
    @Operation(summary = "Desafio do dia (status + questões ou resultado)",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<DailyChallengeResponse> today(
        @AuthenticationPrincipal UserDetails user,
        @RequestParam(defaultValue = "false") boolean deferStart
    ) {
        return ResponseEntity.ok(dailyChallengeService.getToday(user.getUsername(), deferStart));
    }

    @PostMapping("/start")
    @Operation(summary = "Jogar o desafio do dia: inicia o relógio e devolve as questões",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<DailyChallengeResponse> start(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(dailyChallengeService.start(user.getUsername()));
    }

    @PostMapping("/submit")
    @Operation(summary = "Enviar as respostas do desafio do dia",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<DailyChallengeResponse> submit(
        @AuthenticationPrincipal UserDetails user,
        @RequestBody SubmitDailyChallengeRequest request
    ) {
        return ResponseEntity.ok(dailyChallengeService.submit(user.getUsername(), request));
    }

    @GetMapping("/review")
    @Operation(summary = "Revisão do desafio do dia (gabarito + explicações), após concluir",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<DailyChallengeReviewResponse> review(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(dailyChallengeService.review(user.getUsername()));
    }
}
