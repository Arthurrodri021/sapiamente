package com.platform.modules.dashboard;

import com.platform.modules.dashboard.dto.DashboardResponse;
import com.platform.modules.dashboard.dto.PerformanceHistoryResponse;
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

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Dados do painel do aluno")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/me")
    @Operation(summary = "Resumo do aluno autenticado", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<DashboardResponse> getMyDashboard(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(dashboardService.getDashboard(userDetails.getUsername()));
    }

    @GetMapping("/performance-history")
    @Operation(summary = "Histórico de evolução de desempenho", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PerformanceHistoryResponse> getPerformanceHistory(
        @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(dashboardService.getPerformanceHistory(userDetails.getUsername()));
    }
}
