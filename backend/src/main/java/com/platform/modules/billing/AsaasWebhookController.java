package com.platform.modules.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.shared.payment.asaas.AsaasWebhookTranslator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook do Asaas no formato NATIVO do gateway (diferente do WebhookPayload interno).
 * O payload é traduzido pelo AsaasWebhookTranslator e processado pelo ciclo de vida
 * já existente no BillingService (idempotente). Eventos não mapeados ou sem referência
 * respondem 200 para não travar a fila de reentrega do Asaas.
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/webhook/asaas")
@RequiredArgsConstructor
@Tag(name = "Billing", description = "Assinaturas e pagamentos")
public class AsaasWebhookController {

    private final BillingService billingService;
    private final WebhookSignatureVerifier signatureVerifier;
    private final AsaasWebhookTranslator translator;

    @PostMapping
    @Operation(summary = "Endpoint de webhook do gateway Asaas (formato nativo)")
    public ResponseEntity<Void> webhook(
        @RequestBody JsonNode body,
        @RequestHeader(value = "asaas-access-token", required = false) String signature
    ) {
        signatureVerifier.verify(signature);
        translator.translate(body).ifPresent(billingService::handleWebhook);
        return ResponseEntity.ok().build();
    }
}
