package com.platform.modules.billing;

import com.platform.shared.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Valida a autenticidade dos webhooks de pagamento por segredo compartilhado
 * (mecanismo do Asaas: header asaas-access-token configurado no painel).
 * Comparação timing-safe. Em dev/test, sem segredo configurado, a verificação
 * é ignorada para não quebrar o mock. Em PROD, segredo ausente => fail-closed
 * (rejeita o webhook), para não deixar a ativação de assinatura sem autenticação.
 */
@Slf4j
@Component
public class WebhookSignatureVerifier {

    private final String webhookSecret;
    private final boolean prod;

    public WebhookSignatureVerifier(@Value("${platform.billing.webhook-secret:}") String webhookSecret,
                                    Environment environment) {
        this.webhookSecret = webhookSecret;
        this.prod = Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    public void verify(String signature) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            if (prod) {
                log.error("event=webhook_secret_missing_prod — webhook rejeitado (fail-closed)");
                throw BusinessException.unauthorized("Webhook não configurado");
            }
            log.warn("event=webhook_secret_not_configured — verificação de assinatura desativada (dev/test)");
            return;
        }
        boolean valid = signature != null && MessageDigest.isEqual(
            signature.getBytes(StandardCharsets.UTF_8),
            webhookSecret.getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            log.warn("event=webhook_invalid_signature");
            throw BusinessException.unauthorized("Assinatura de webhook inválida");
        }
    }
}
