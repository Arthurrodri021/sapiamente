package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminChallengeDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Administração de desafios (metas/challenges) — somente ADMIN. */
@RestController
@RequestMapping("/api/admin/challenges")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Desafios", description = "Desafios/metas: listar, criar, editar e remover (somente ADMIN)")
public class AdminChallengeController {

    private final AdminChallengeService challengeService;

    @GetMapping
    @Operation(summary = "Listar desafios", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ChallengeResponse>> list(@RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(challengeService.list(active));
    }

    @GetMapping("/subjects")
    @Operation(summary = "Disciplinas disponíveis para o filtro de conteúdo",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<String>> subjects() {
        return ResponseEntity.ok(challengeService.availableSubjects());
    }

    @PostMapping
    @Operation(summary = "Criar desafio", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ChallengeResponse> create(@Valid @RequestBody CreateChallengeRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(challengeService.create(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar desafio", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ChallengeResponse> update(@PathVariable UUID id,
                                                     @Valid @RequestBody UpdateChallengeRequest req) {
        return ResponseEntity.ok(challengeService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remover desafio", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        challengeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Ativar/desativar desafio", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ChallengeResponse> setActive(@PathVariable UUID id,
                                                       @Valid @RequestBody UpdateActiveRequest req) {
        return ResponseEntity.ok(challengeService.setActive(id, req.active()));
    }
}
