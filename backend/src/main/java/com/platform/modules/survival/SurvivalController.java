package com.platform.modules.survival;

import com.platform.modules.survival.dto.SubmitSurvivalAnswerRequest;
import com.platform.modules.survival.dto.SurvivalAnswerResponse;
import com.platform.modules.survival.dto.SurvivalStateResponse;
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

/** Dinâmica 3 — Modo Sobrevivência (Morte Súbita). */
@RestController
@RequestMapping("/api/survival")
@RequiredArgsConstructor
@Tag(name = "Morte Súbita", description = "Dinâmica 3: 1 vida, maior sequência de acertos + ranking")
public class SurvivalController {

    private final SurvivalService survivalService;

    @PostMapping("/start")
    @Operation(summary = "Iniciar (ou retomar) uma rodada de Morte Súbita",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<SurvivalStateResponse> start(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(survivalService.start(user.getUsername()));
    }

    @PostMapping("/answer")
    @Operation(summary = "Responder a questão pendente da rodada",
        security = @SecurityRequirement(name = "bearerAuth"))
    @EncryptedResponse
    public ResponseEntity<SurvivalAnswerResponse> answer(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody SubmitSurvivalAnswerRequest request
    ) {
        return ResponseEntity.ok(survivalService.answer(user.getUsername(), request));
    }
}
