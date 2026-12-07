package com.platform.modules.auth;

import com.platform.modules.auth.dto.*;
import com.platform.modules.auth.GoogleAuthService;
import com.platform.shared.security.turnstile.TurnstileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Autenticação, registro e recuperação de acesso")
public class AuthController {

    private final AuthService authService;
    private final GoogleAuthService googleAuthService;
    private final TurnstileService turnstileService;

    // Header enviado pelo widget Turnstile do frontend. required=false: ausente => token null
    // => TurnstileService faz no-op quando desativado (dev/test) e 400 quando ativo sem token.
    private static final String TURNSTILE_HEADER = "cf-turnstile-response";

    @PostMapping("/register")
    @Operation(summary = "Cadastro de novo usuário")
    public ResponseEntity<RegisterResponse> register(
        @Valid @RequestBody RegisterRequest request,
        @RequestHeader(value = TURNSTILE_HEADER, required = false) String turnstileToken
    ) {
        turnstileService.verifyOrThrow(turnstileToken);
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Login")
    public ResponseEntity<LoginResponse> login(
        @Valid @RequestBody LoginRequest request,
        @RequestHeader(value = TURNSTILE_HEADER, required = false) String turnstileToken
    ) {
        turnstileService.verifyOrThrow(turnstileToken);
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renovar access token via refresh token")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout — revoga o refresh token")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Solicitar recuperação de senha")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
        @Valid @RequestBody ForgotPasswordRequest request,
        @RequestHeader(value = TURNSTILE_HEADER, required = false) String turnstileToken
    ) {
        turnstileService.verifyOrThrow(turnstileToken);
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Redefinir senha via token")
    public ResponseEntity<ForgotPasswordResponse> resetPassword(
        @Valid @RequestBody ResetPasswordRequest request,
        @RequestHeader(value = TURNSTILE_HEADER, required = false) String turnstileToken
    ) {
        turnstileService.verifyOrThrow(turnstileToken);
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    @GetMapping("/confirm-email")
    @Operation(summary = "Confirmar e-mail via token")
    public ResponseEntity<LoginResponse> confirmEmail(@RequestParam String token) {
        return ResponseEntity.ok(authService.confirmEmail(token));
    }

    @PostMapping("/resend-confirmation")
    @Operation(summary = "Reenviar e-mail de confirmação")
    public ResponseEntity<ForgotPasswordResponse> resendConfirmation(
        @Valid @RequestBody ResendConfirmationRequest request
    ) {
        return ResponseEntity.ok(authService.resendConfirmation(request));
    }

    @PostMapping("/google")
    @Operation(summary = "Login ou cadastro via Google OAuth")
    public ResponseEntity<LoginResponse> googleAuth(@Valid @RequestBody GoogleAuthRequest request) {
        return ResponseEntity.ok(googleAuthService.googleAuth(request));
    }
}
