package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminDashboardDtos.DashboardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard administrativo: visão operacional (banco) + observabilidade (Micrometer). Somente ADMIN. */
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Dashboard", description = "Visão geral: KPIs operacionais e métricas do sistema (somente ADMIN)")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    @GetMapping
    @Operation(summary = "Visão geral do sistema", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<DashboardResponse> get() {
        return ResponseEntity.ok(dashboardService.getDashboard());
    }
}
