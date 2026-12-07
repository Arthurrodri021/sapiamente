package com.platform.modules.challenges;

import com.platform.modules.challenges.dto.StudentChallengeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Metas do aluno (desafios configurados pelo admin) com o progresso do ciclo vigente. */
@RestController
@RequestMapping("/api/challenges")
@RequiredArgsConstructor
@Tag(name = "Desafios (metas)", description = "Metas ativas + progresso do aluno no ciclo")
public class ChallengeController {

    private final ChallengeService challengeService;

    @GetMapping
    @Operation(summary = "Metas ativas do aluno (com progresso)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<StudentChallengeResponse>> myChallenges(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(challengeService.listForUser(user.getUsername()));
    }
}
