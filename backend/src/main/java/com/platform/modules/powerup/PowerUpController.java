package com.platform.modules.powerup;

import com.platform.modules.powerup.dto.PowerUpGrantDto;
import com.platform.modules.powerup.dto.PowerUpItemDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/roleta/powerups")
@RequiredArgsConstructor
@Tag(name = "Power-ups", description = "Power-ups da Trilha (inventário e recompensa dobrada)")
public class PowerUpController {

    private final PowerUpService powerUpService;

    @GetMapping
    @Operation(summary = "Inventário de power-ups do usuário", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<PowerUpItemDto>> inventory(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(powerUpService.inventory(userDetails.getUsername()));
    }

    @PostMapping("/grants/{grantId}/double")
    @Operation(summary = "Dobrar o power-up ganho (após assistir AD)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<PowerUpGrantDto> doubleGrant(
        @PathVariable String grantId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(powerUpService.doubleGrant(userDetails.getUsername(), UUID.fromString(grantId)));
    }
}
