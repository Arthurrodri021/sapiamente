package com.platform.modules.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.shared.payment.dto.GooglePlayVerifyRequest;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Assinatura pelo Google Play Billing (app Android). */
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
@Tag(name = "Billing", description = "Assinaturas e pagamentos")
public class GooglePlayBillingController {

    private final GooglePlayBillingService googlePlayBillingService;

    @PostMapping("/google/verify")
    @Operation(summary = "Conferir uma compra do Google Play e liberar o Premium (também usado para restaurar)")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<SubscriptionStatusResponse> verify(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody GooglePlayVerifyRequest request
    ) {
        return ResponseEntity.ok(googlePlayBillingService.verify(user.getUsername(), request));
    }

    @PostMapping("/webhook/google")
    @Operation(summary = "Notificações em tempo real do Google Play (push do Pub/Sub)")
    public ResponseEntity<Void> notification(
        @RequestParam(value = "token", required = false) String token,
        @RequestBody(required = false) JsonNode body
    ) {
        googlePlayBillingService.handleNotification(token, body);
        return ResponseEntity.ok().build();
    }
}
