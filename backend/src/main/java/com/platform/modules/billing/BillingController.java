package com.platform.modules.billing;

import com.platform.modules.coupons.CouponBenefitService;
import com.platform.modules.coupons.dto.CouponRedeemResponse;
import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.CouponPreviewResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
@Tag(name = "Billing", description = "Assinaturas e pagamentos")
public class BillingController {

    private final BillingService billingService;
    private final WebhookSignatureVerifier signatureVerifier;
    private final CouponBenefitService couponBenefitService;

    @PostMapping("/checkout")
    @Operation(summary = "Iniciar checkout para um plano")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<CheckoutResponse> createCheckout(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody CheckoutRequest request
    ) {
        return ResponseEntity.ok(billingService.createCheckout(user.getUsername(), request));
    }

    @GetMapping("/subscription")
    @Operation(summary = "Status da assinatura do usuário autenticado")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<SubscriptionStatusResponse> getSubscription(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(billingService.getSubscriptionStatus(user.getUsername()));
    }

    @GetMapping("/coupons/{code}")
    @Operation(summary = "Validar um cupom e obter o desconto (preview do checkout)")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<CouponPreviewResponse> previewCoupon(
        @AuthenticationPrincipal UserDetails user, @PathVariable String code) {
        return ResponseEntity.ok(billingService.previewCoupon(user.getUsername(), code));
    }

    @PostMapping("/coupons/{code}/redeem")
    @Operation(summary = "Resgatar um cupom de benefício direto (moedas, Premium, corações, simulado grátis)")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<CouponRedeemResponse> redeemCoupon(
        @AuthenticationPrincipal UserDetails user, @PathVariable String code) {
        return ResponseEntity.ok(couponBenefitService.redeem(user.getUsername(), code));
    }

    @DeleteMapping("/subscription/{subscriptionId}")
    @Operation(summary = "Cancelar assinatura")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<Void> cancelSubscription(
        @AuthenticationPrincipal UserDetails user,
        @PathVariable String subscriptionId
    ) {
        billingService.cancelSubscription(user.getUsername(), subscriptionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/webhook")
    @Operation(summary = "Endpoint de webhook do gateway de pagamento (formato interno)")
    public ResponseEntity<Void> webhook(
        @RequestBody WebhookPayload payload,
        @RequestHeader(value = "asaas-access-token", required = false) String signature
    ) {
        signatureVerifier.verify(signature);
        billingService.handleWebhook(payload);
        return ResponseEntity.ok().build();
    }
}
