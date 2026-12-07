package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminUserDtos.*;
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

/** Administração de usuários (somente ADMIN): listagem e alteração manual de plano. */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Usuários", description = "Listagem de usuários e alteração manual de plano (somente ADMIN)")
public class AdminUserController {

    private final AdminUserService userService;

    @GetMapping
    @Operation(summary = "Listar usuários", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<UserAdminResponse>> list() {
        return ResponseEntity.ok(userService.listUsers());
    }

    @PatchMapping("/{id}/plan")
    @Operation(summary = "Alterar plano manualmente (sem cobrança)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<UserAdminResponse> changePlan(
        @PathVariable String id,
        @Valid @RequestBody ChangePlanRequest req,
        @AuthenticationPrincipal UserDetails admin) {
        return ResponseEntity.ok(userService.changePlan(id, req, admin != null ? admin.getUsername() : null));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Alterar status da conta (ACTIVE/INACTIVE)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<UserAdminResponse> changeStatus(
        @PathVariable String id,
        @Valid @RequestBody ChangeStatusRequest req,
        @AuthenticationPrincipal UserDetails admin) {
        return ResponseEntity.ok(userService.changeStatus(id, req, admin != null ? admin.getUsername() : null));
    }
}
