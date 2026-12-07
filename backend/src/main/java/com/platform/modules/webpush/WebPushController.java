package com.platform.modules.webpush;

import com.platform.modules.webpush.dto.WebPushPublicKeyResponse;
import com.platform.modules.webpush.dto.WebPushSubscriptionRequest;
import com.platform.modules.webpush.dto.WebPushUnsubscribeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
@Tag(name = "Web Push", description = "Notificações push no navegador (VAPID)")
@SecurityRequirement(name = "bearerAuth")
public class WebPushController {

    private final WebPushService webPushService;

    @GetMapping("/public-key")
    @Operation(summary = "Chave pública VAPID para o subscribe do navegador (enabled=false se o push estiver desligado)")
    public ResponseEntity<WebPushPublicKeyResponse> publicKey() {
        return ResponseEntity.ok(webPushService.publicKey());
    }

    @PostMapping("/subscriptions")
    @Operation(summary = "Salvar/atualizar a assinatura de push deste navegador")
    public ResponseEntity<Void> subscribe(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody WebPushSubscriptionRequest request,
        @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent
    ) {
        webPushService.subscribe(user.getUsername(), request, userAgent);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subscriptions")
    @Operation(summary = "Remover a assinatura de push deste navegador (por endpoint)")
    public ResponseEntity<Void> unsubscribe(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody WebPushUnsubscribeRequest request
    ) {
        webPushService.unsubscribe(user.getUsername(), request.endpoint());
        return ResponseEntity.noContent().build();
    }
}
