package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminRoletaDtos.*;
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

/** Administração das roletas curadas (somente ADMIN). */
@RestController
@RequestMapping("/api/admin/roleta")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Roleta", description = "Roletas curadas: CRUD, picker de questões e métricas (somente ADMIN)")
public class AdminRoletaController {

    private final AdminRoletaService roletaService;

    @GetMapping("/trilhas")
    @Operation(summary = "Listar roletas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<RoletaTrilhaResponse>> list() {
        return ResponseEntity.ok(roletaService.list());
    }

    @PostMapping("/trilhas")
    @Operation(summary = "Criar roleta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<RoletaTrilhaResponse> create(@Valid @RequestBody CreateRoletaTrilhaRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roletaService.create(req));
    }

    @PutMapping("/trilhas/{id}")
    @Operation(summary = "Editar roleta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<RoletaTrilhaResponse> update(@PathVariable UUID id,
                                                       @Valid @RequestBody UpdateRoletaTrilhaRequest req) {
        return ResponseEntity.ok(roletaService.update(id, req));
    }

    @DeleteMapping("/trilhas/{id}")
    @Operation(summary = "Remover roleta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        roletaService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/subjects")
    @Operation(summary = "Customizar trilha por disciplina (nome/emoji/plano)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> upsertSubjectOverride(@Valid @RequestBody UpsertSubjectOverrideRequest req) {
        roletaService.upsertSubjectOverride(req);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subjects")
    @Operation(summary = "Restaurar trilha por disciplina ao padrão", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> resetSubjectOverride(@RequestParam String subject) {
        roletaService.resetSubjectOverride(subject);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/questions/search")
    @Operation(summary = "Buscar questões (picker)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<RoletaQuestionSearchItem>> searchQuestions(
        @RequestParam(required = false) String subject,
        @RequestParam(required = false) String tag,
        @RequestParam(required = false) String q) {
        return ResponseEntity.ok(roletaService.searchQuestions(subject, tag, q));
    }

    @GetMapping("/metrics")
    @Operation(summary = "Métricas de jogadas por roleta", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<RoletaMetricsResponse>> metrics() {
        return ResponseEntity.ok(roletaService.metrics());
    }
}
