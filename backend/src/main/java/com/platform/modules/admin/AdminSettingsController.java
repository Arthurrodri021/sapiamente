package com.platform.modules.admin;

import com.platform.modules.admin.dto.SettingResponse;
import com.platform.modules.admin.dto.UpdateSettingRequest;
import com.platform.shared.settings.AppSetting;
import com.platform.shared.settings.SettingsService;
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

/**
 * Parâmetros editáveis em runtime (Admin → Configurações). Todas as rotas exigem ADMIN.
 */
@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Configurações", description = "Parâmetros de gamificação/economia (somente ADMIN)")
public class AdminSettingsController {

    private final SettingsService settingsService;

    @GetMapping
    @Operation(summary = "Listar parâmetros", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<SettingResponse>> list() {
        return ResponseEntity.ok(settingsService.listAll().stream().map(this::toResponse).toList());
    }

    @PutMapping
    @Operation(summary = "Atualizar parâmetros (lote)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<SettingResponse>> update(
        @Valid @RequestBody List<UpdateSettingRequest> updates,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        String by = userDetails != null ? userDetails.getUsername() : null;
        List<SettingResponse> result = updates.stream()
            .map(u -> toResponse(settingsService.update(u.key(), u.value(), by)))
            .toList();
        return ResponseEntity.ok(result);
    }

    private SettingResponse toResponse(AppSetting s) {
        return new SettingResponse(
            s.getKey(), s.getValue(), s.getValueType(), s.getDescription(),
            s.getUpdatedAt() != null ? s.getUpdatedAt().toString() : null,
            s.getUpdatedBy()
        );
    }
}
