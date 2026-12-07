package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminPowerUpDtos.*;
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

/** Administração do catálogo de power-ups da Trilha — somente ADMIN. */
@RestController
@RequestMapping("/api/admin/powerups")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Power-ups", description = "Catálogo de power-ups: listar, criar, editar e remover (somente ADMIN)")
public class AdminPowerUpController {

    private final AdminPowerUpService service;

    @GetMapping
    @Operation(summary = "Listar power-ups", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<PowerUpResponse>> list() {
        return ResponseEntity.ok(service.list());
    }

    @PostMapping
    @Operation(summary = "Criar power-up", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PowerUpResponse> create(@Valid @RequestBody CreatePowerUpRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req));
    }

    @PutMapping("/{code}")
    @Operation(summary = "Editar power-up", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PowerUpResponse> update(@PathVariable String code,
                                                  @Valid @RequestBody UpdatePowerUpRequest req) {
        return ResponseEntity.ok(service.update(code, req));
    }

    @DeleteMapping("/{code}")
    @Operation(summary = "Remover power-up", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> delete(@PathVariable String code) {
        service.delete(code);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{code}/active")
    @Operation(summary = "Ativar/desativar power-up", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PowerUpResponse> setActive(@PathVariable String code,
                                                     @RequestBody UpdateActiveRequest req) {
        return ResponseEntity.ok(service.setActive(code, req.active()));
    }
}
