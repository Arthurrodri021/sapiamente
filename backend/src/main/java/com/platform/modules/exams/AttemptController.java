package com.platform.modules.exams;

import com.platform.modules.exams.dto.*;
import com.platform.shared.security.EncryptedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "Attempts", description = "Tentativas de simulado")
public class AttemptController {

    private final AttemptService attemptService;

    @PostMapping("/api/exams/{examId}/attempts")
    @Operation(summary = "Iniciar tentativa", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AttemptStartResponse> startAttempt(
        @PathVariable String examId,
        @RequestBody(required = false) StartAttemptRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        String language = request != null ? request.language() : null;
        boolean adReward = request != null && Boolean.TRUE.equals(request.adReward());
        return ResponseEntity.ok(attemptService.startAttempt(examId, language, adReward, userDetails.getUsername()));
    }

    @GetMapping("/api/attempts/{attemptId}/questions/{questionNumber}")
    @Operation(summary = "Buscar questão da tentativa", security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<QuestionResponse> getQuestion(
        @PathVariable String attemptId,
        @PathVariable int questionNumber,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.getQuestion(attemptId, questionNumber, userDetails.getUsername()));
    }

    @PostMapping("/api/attempts/{attemptId}/answers")
    @Operation(summary = "Enviar resposta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Map<String, Boolean>> submitAnswer(
        @PathVariable String attemptId,
        @Valid @RequestBody SubmitAnswerRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        boolean saved = attemptService.submitAnswer(attemptId, request, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("saved", saved));
    }

    @PostMapping("/api/attempts/{attemptId}/pause")
    @Operation(summary = "Pausar tentativa (congela o tempo no servidor)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Map<String, Boolean>> pauseAttempt(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        attemptService.pauseAttempt(attemptId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("saved", true));
    }

    @PostMapping("/api/attempts/{attemptId}/resume")
    @Operation(summary = "Retomar tentativa (tempo restante autoritativo)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AttemptResumeResponse> resumeAttempt(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.resumeAttempt(attemptId, userDetails.getUsername()));
    }

    @PostMapping("/api/attempts/{attemptId}/finish")
    @Operation(summary = "Finalizar tentativa", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<FinishAttemptResponse> finishAttempt(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.finishAttempt(attemptId, userDetails.getUsername()));
    }

    @GetMapping("/api/attempts/{attemptId}/answers")
    @Operation(summary = "Respostas da tentativa (para retomar)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<AttemptAnswerDetailResponse>> getAttemptAnswers(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.getAttemptAnswers(attemptId, userDetails.getUsername()));
    }

    @GetMapping("/api/attempts/{attemptId}/result")
    @Operation(summary = "Resultado (nota/TRI) de uma tentativa finalizada — para a revisão",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<FinishAttemptResponse> getAttemptResult(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.getResult(attemptId, userDetails.getUsername()));
    }

    @PostMapping("/api/attempts/{attemptId}/unlock-score")
    @Operation(summary = "Liberar a nota completa (Free) após assistir ao anúncio Premiado",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<FinishAttemptResponse> unlockScore(
        @PathVariable String attemptId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.unlockScoreWithAd(attemptId, userDetails.getUsername()));
    }

    @GetMapping("/api/attempts")
    @Operation(summary = "Listar tentativas do usuário", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<AttemptSummaryResponse>> listAttempts(
        @RequestParam(required = false) String status,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(attemptService.listAttempts(userDetails.getUsername(), status));
    }
}
