package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminEconomyDtos.*;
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
import java.util.UUID;

/** Administração de economia (somente ADMIN): planos, pacotes de moedas e concessões. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Economia", description = "Preços de planos, pacotes de moedas e concessões (somente ADMIN)")
public class AdminEconomyController {

    private final AdminEconomyService economyService;

    @GetMapping("/plans")
    @Operation(summary = "Listar planos (todos)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<PlanAdminResponse>> listPlans() {
        return ResponseEntity.ok(economyService.listPlans());
    }

    @PatchMapping("/plans/{id}")
    @Operation(summary = "Atualizar plano (nome/preço/ativo)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PlanAdminResponse> updatePlan(
        @PathVariable String id, @Valid @RequestBody UpdatePlanRequest req) {
        return ResponseEntity.ok(economyService.updatePlan(id, req));
    }

    @GetMapping("/coin-packages")
    @Operation(summary = "Listar pacotes de moedas (todos)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<CoinPackageAdminResponse>> listCoinPackages() {
        return ResponseEntity.ok(economyService.listCoinPackages());
    }

    @PatchMapping("/coin-packages/{id}")
    @Operation(summary = "Atualizar pacote de moedas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<CoinPackageAdminResponse> updateCoinPackage(
        @PathVariable UUID id, @Valid @RequestBody UpdateCoinPackageRequest req) {
        return ResponseEntity.ok(economyService.updateCoinPackage(id, req));
    }

    @PostMapping("/users/grant")
    @Operation(summary = "Conceder moedas/vidas a um usuário", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<GrantResponse> grant(
        @Valid @RequestBody GrantRequest req, @AuthenticationPrincipal UserDetails admin) {
        return ResponseEntity.ok(economyService.grant(req, admin != null ? admin.getUsername() : null));
    }
}
