package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminInsightsDtos.ConversionInsightsResponse;
import com.platform.modules.admin.dto.AdminInsightsDtos.DifficultyInsightsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Área "Inteligência" do admin: onde os alunos mais erram e por que não viram Premium (somente ADMIN).
 */
@RestController
@RequestMapping("/api/admin/insights")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Inteligência", description = "Análises de aprendizado e conversão (somente ADMIN)")
public class AdminInsightsController {

    private final AdminInsightsService insightsService;

    @GetMapping("/difficulties")
    @Operation(summary = "Onde os alunos mais erram", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<DifficultyInsightsResponse> difficulties(
        @RequestParam(defaultValue = "30") int days,
        @RequestParam(defaultValue = "ALL") String source,
        @RequestParam(defaultValue = "") String examType,
        @RequestParam(required = false) Integer minAnswers
    ) {
        return ResponseEntity.ok(insightsService.difficulties(days, source, examType, minAnswers));
    }

    @GetMapping("/conversion")
    @Operation(summary = "Por que não viram Premium", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ConversionInsightsResponse> conversion(@RequestParam(defaultValue = "0") int days) {
        return ResponseEntity.ok(insightsService.conversion(days));
    }
}
