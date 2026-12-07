package com.platform.modules.auth;

import com.platform.modules.auth.dto.AppHandoffDtos.AppHandoffResponse;
import com.platform.modules.auth.dto.AppHandoffDtos.RedeemAppHandoffRequest;
import com.platform.modules.auth.dto.LoginResponse;
import com.platform.shared.exception.BusinessException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/**
 * Continuidade de login web → app. A criação fica em {@code /api/users/me/...} (exige o JWT do
 * site; o interceptor do web não envia token para rotas {@code /auth/}); o resgate é público,
 * pois o app ainda não tem sessão — a prova de identidade é o próprio código de uso único.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Autenticação, registro e recuperação de acesso")
public class AppHandoffController {

    private final AppHandoffService appHandoffService;

    @PostMapping("/api/users/me/app-handoff")
    @Operation(summary = "Gera um código de uso único para abrir o app já logado")
    public ResponseEntity<AppHandoffResponse> create(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw BusinessException.unauthorized("Faça login para continuar");
        return ResponseEntity.ok(appHandoffService.create(userDetails.getUsername()));
    }

    @PostMapping("/api/auth/app-handoff/redeem")
    @Operation(summary = "App troca o código de uso único pela sessão do usuário")
    public ResponseEntity<LoginResponse> redeem(@Valid @RequestBody RedeemAppHandoffRequest request) {
        return ResponseEntity.ok(appHandoffService.redeem(request.code()));
    }
}
