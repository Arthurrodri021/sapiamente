package com.platform.modules.admin;

import com.platform.modules.admin.dto.ExamAccessPointResponse;
import com.platform.modules.admin.dto.ExamMetricsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Métricas de utilização das provas (somente ADMIN).
 */
@RestController
@RequestMapping("/api/admin/metrics")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Métricas", description = "Métricas de utilização das provas (somente ADMIN)")
public class AdminMetricsController {

    private final AdminMetricsService metricsService;

    @GetMapping("/exams")
    @Operation(summary = "Métricas de todas as provas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ExamMetricsResponse>> listExamMetrics() {
        return ResponseEntity.ok(metricsService.listExamMetrics());
    }

    @GetMapping("/exams/{examId}/access")
    @Operation(summary = "Acessos por dia de uma prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ExamAccessPointResponse>> examAccess(
        @PathVariable UUID examId,
        @RequestParam(defaultValue = "30") int days
    ) {
        return ResponseEntity.ok(metricsService.examAccess(examId, days));
    }
}
