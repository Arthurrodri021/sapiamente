package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminReportDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Moderação de questões reportadas (somente ADMIN). */
@RestController
@RequestMapping("/api/admin/reported-questions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Conteúdo", description = "Fila de questões reportadas: listar, detalhar, resolver e histórico (somente ADMIN)")
public class AdminReportController {

    private final AdminReportService reportService;

    @GetMapping
    @Operation(summary = "Listar questões reportadas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ReportedQuestionResponse>> list() {
        return ResponseEntity.ok(reportService.list());
    }

    @GetMapping("/history")
    @Operation(summary = "Histórico de moderação (resolvidas)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ResolvedReportResponse>> history() {
        return ResponseEntity.ok(reportService.history());
    }

    @GetMapping("/{questionId}")
    @Operation(summary = "Detalhe de uma questão reportada (denúncias, motivos, preview)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ReportedQuestionDetailResponse> detail(@PathVariable String questionId) {
        return ResponseEntity.ok(reportService.detail(questionId));
    }

    @PostMapping("/{questionId}/resolve")
    @Operation(summary = "Resolver questão reportada (revisar | remover)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> resolve(
        @PathVariable String questionId,
        @Valid @RequestBody ResolveReportRequest req,
        @AuthenticationPrincipal UserDetails admin
    ) {
        reportService.resolve(questionId, req.action(), admin != null ? admin.getUsername() : null);
        return ResponseEntity.noContent().build();
    }
}
