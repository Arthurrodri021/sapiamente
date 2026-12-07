package com.platform.modules.marathon;

import com.platform.modules.marathon.dto.MarathonAnswerResponse;
import com.platform.modules.marathon.dto.MarathonStateResponse;
import com.platform.modules.marathon.dto.MarathonSummaryResponse;
import com.platform.modules.marathon.dto.SubmitMarathonAnswerRequest;
import com.platform.shared.security.EncryptedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dinâmica 2 — Maratona de Pontos Ilimitada. */
@RestController
@RequestMapping("/api/marathon")
@RequiredArgsConstructor
@Tag(name = "Maratona", description = "Dinâmica 2: pontos ilimitados com combos + ranking cumulativo")
public class MarathonController {

    private final MarathonService marathonService;

    @PostMapping("/start")
    @Operation(summary = "Iniciar (ou retomar) uma sessão de Maratona",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<MarathonStateResponse> start(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(marathonService.start(user.getUsername()));
    }

    @PostMapping("/answer")
    @Operation(summary = "Responder a questão pendente da sessão",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<MarathonAnswerResponse> answer(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody SubmitMarathonAnswerRequest request
    ) {
        return ResponseEntity.ok(marathonService.answer(user.getUsername(), request));
    }

    @PostMapping("/end")
    @Operation(summary = "Encerrar a sessão em andamento (resumo + posição no ranking)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<MarathonSummaryResponse> end(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(marathonService.end(user.getUsername()));
    }
}
