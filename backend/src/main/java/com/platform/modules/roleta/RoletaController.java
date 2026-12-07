package com.platform.modules.roleta;

import com.platform.modules.roleta.dto.*;
import com.platform.shared.security.EncryptedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/roleta")
@RequiredArgsConstructor
@Tag(name = "Roleta", description = "Prática gamificada por trilha")
public class RoletaController {

    private final RoletaService roletaService;
    private final RoletaStatsService roletaStatsService;

    @GetMapping("/stats")
    @Operation(summary = "Evolução de desempenho na roleta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<com.platform.modules.roleta.dto.RoletaStatsResponse> getStats(
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaStatsService.getStats(userDetails.getUsername()));
    }

    @GetMapping("/config")
    @Operation(summary = "Configuração da Roleta (feature flags)")
    public ResponseEntity<RoletaConfigResponse> getConfig() {
        return ResponseEntity.ok(roletaService.getConfig());
    }

    @GetMapping("/hearts")
    @Operation(summary = "Estado dos corações (vidas) do usuário", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<HeartsResponse> getHearts(
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.getHearts(userDetails.getUsername()));
    }

    @PostMapping("/hearts/buy")
    @Operation(summary = "Comprar corações com moedas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<HeartsResponse> buyHearts(
        @RequestBody BuyHeartsRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.buyHearts(userDetails.getUsername(), request.pack()));
    }

    @GetMapping("/trilhas")
    @Operation(summary = "Listar trilhas disponíveis", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<TrilhaItem>> getTrilhas(
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.getTrilhas(userDetails.getUsername()));
    }

    @GetMapping("/trilhas/{trilhaId}/questoes")
    @Operation(summary = "Lote de questões de uma trilha (sem gabarito, tamanho limitado)", security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<TrilhaQuestionsResponse> getQuestoes(
        @PathVariable String trilhaId,
        @RequestParam(required = false) List<String> excludeIds,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        java.util.Set<String> exclude = excludeIds == null ? java.util.Set.of() : new java.util.HashSet<>(excludeIds);
        return ResponseEntity.ok(roletaService.getQuestionsForTrilha(trilhaId, exclude, userDetails.getUsername()));
    }

    @PostMapping("/sessions")
    @Operation(summary = "Iniciar ou retomar sessão", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<StartSessionResponse> startSession(
        @RequestBody StartSessionRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.startSession(request, userDetails.getUsername()));
    }

    @GetMapping("/sessions/active")
    @Operation(summary = "Sessão ativa para uma trilha", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<StartSessionResponse> getActiveSession(
        @RequestParam String trilhaId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return roletaService.getActiveSession(trilhaId, userDetails.getUsername())
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/sessions/{sessionId}/answers")
    @Operation(summary = "Enviar resposta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<SubmitRoletaAnswerResponse> submitAnswer(
        @PathVariable String sessionId,
        @RequestBody SubmitRoletaAnswerRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.submitAnswer(sessionId, request, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/powerups/{code}/activate")
    @Operation(summary = "Ativar um power-up na partida", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<com.platform.modules.powerup.dto.ActivatePowerUpResponse> activatePowerUp(
        @PathVariable String sessionId,
        @PathVariable String code,
        @RequestBody ActivatePowerUpRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(
            roletaService.activatePowerUp(sessionId, code, request.questionId(), userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/finish")
    @Operation(summary = "Finalizar sessão", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<FinishRoletaSessionResponse> finishSession(
        @PathVariable String sessionId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.finishSession(sessionId, userDetails.getUsername()));
    }

    @PostMapping("/sessions/{sessionId}/abandon")
    @Operation(summary = "Abandonar sessão (resumo parcial)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<FinishRoletaSessionResponse> abandonSession(
        @PathVariable String sessionId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(roletaService.abandonSession(sessionId, userDetails.getUsername()));
    }
}
