package com.platform.shared.payment.asaas;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Traduz o payload nativo de webhook do Asaas para o WebhookPayload interno
 * (provider-agnóstico) processado pelo BillingService.
 *
 * Eventos de pagamento:  { "event": "...", "payment": { id, subscription, paymentLink, externalReference, status } }
 * Eventos de assinatura: { "event": "...", "subscription": { id, externalReference, status } }
 *
 * externalReference tem o formato "<userUuid>|<planId>" (definido na criação do payment link).
 * Pagamentos criados a partir de payment link podem vir SEM externalReference — nesse caso
 * o valor é buscado no próprio link via GET /paymentLinks/{id}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AsaasWebhookTranslator {

    private static final Map<String, String> PAYMENT_EVENTS = Map.of(
        "PAYMENT_CONFIRMED", "PAYMENT_CONFIRMED",
        "PAYMENT_RECEIVED", "PAYMENT_CONFIRMED",
        "PAYMENT_OVERDUE", "PAYMENT_FAILED",
        "PAYMENT_REFUNDED", "SUBSCRIPTION_CANCELLED",
        "PAYMENT_CHARGEBACK_REQUESTED", "SUBSCRIPTION_CANCELLED"
    );

    private static final Map<String, String> SUBSCRIPTION_EVENTS = Map.of(
        "SUBSCRIPTION_DELETED", "SUBSCRIPTION_CANCELLED",
        "SUBSCRIPTION_INACTIVATED", "SUBSCRIPTION_CANCELLED"
    );

    /** Marcador da 3ª parte do externalReference que identifica uma compra de moedas (avulsa). */
    private static final String COINS_MARKER = "COINS";

    private final AsaasApi asaasApi;

    /** Optional.empty() => evento deve ser ignorado (controller responde 200 mesmo assim). */
    public Optional<WebhookPayload> translate(JsonNode body) {
        String asaasEvent = body == null ? null : textOrNull(body, "event");
        if (asaasEvent == null) {
            log.warn("event=asaas_webhook_missing_event");
            return Optional.empty();
        }
        if (PAYMENT_EVENTS.containsKey(asaasEvent)) {
            return translatePayment(asaasEvent, body.path("payment"));
        }
        if (SUBSCRIPTION_EVENTS.containsKey(asaasEvent)) {
            return translateSubscription(asaasEvent, body.path("subscription"));
        }
        log.info("event=asaas_webhook_ignored providerEvent={}", asaasEvent);
        return Optional.empty();
    }

    private Optional<WebhookPayload> translatePayment(String asaasEvent, JsonNode payment) {
        String externalReference = textOrNull(payment, "externalReference");
        if (externalReference == null) {
            String paymentLinkId = textOrNull(payment, "paymentLink");
            if (paymentLinkId != null) {
                externalReference = fetchExternalReference(paymentLinkId);
            }
        }

        // Compra de moedas (userId|packageCode|COINS): fluxo próprio, crédito idempotente no BillingService.
        if (isCoinReference(externalReference)) {
            return translateCoinPayment(asaasEvent, payment, externalReference);
        }

        ExternalReference reference = parseExternalReference(asaasEvent, externalReference);
        if (reference == null) {
            return Optional.empty();
        }

        // providerId = id da assinatura no Asaas quando presente (vira providerSubscriptionId);
        // pagamento avulso (sem assinatura) usa o id do próprio pagamento.
        String subscriptionId = textOrNull(payment, "subscription");
        String providerId = subscriptionId != null ? subscriptionId : textOrNull(payment, "id");

        // Cupom (3ª parte do externalReference) viaja no metadata p/ o BillingService finalizar o resgate.
        Map<String, Object> metadata = reference.couponCode() == null
            ? null : Map.of("couponCode", reference.couponCode());

        return Optional.of(new WebhookPayload(
            PAYMENT_EVENTS.get(asaasEvent),
            providerId,
            textOrNull(payment, "status"),
            reference.userId(),
            reference.planId(),
            metadata
        ));
    }

    /** externalReference no formato "userId|packageCode|COINS" (3ª parte = marcador COINS). */
    private boolean isCoinReference(String externalReference) {
        if (externalReference == null) return false;
        String[] parts = externalReference.split("\\|", 3);
        return parts.length == 3 && COINS_MARKER.equalsIgnoreCase(parts[2].trim());
    }

    /**
     * Compra de moedas: só credita na confirmação do pagamento (PAYMENT_CONFIRMED/RECEIVED).
     * Overdue/refund/chargeback de moedas são ignorados (MVP: não há débito de moedas por estorno).
     * providerId = id do pagamento no Asaas — usado como chave de idempotência do crédito.
     */
    private Optional<WebhookPayload> translateCoinPayment(String asaasEvent, JsonNode payment, String externalReference) {
        if (!"PAYMENT_CONFIRMED".equals(PAYMENT_EVENTS.get(asaasEvent))) {
            log.info("event=asaas_webhook_coins_ignored providerEvent={}", asaasEvent);
            return Optional.empty();
        }
        String[] parts = externalReference.split("\\|", 3);
        String userId = parts[0].trim();
        String packageCode = parts[1].trim();
        if (userId.isBlank() || packageCode.isBlank()) {
            log.warn("event=asaas_webhook_invalid_coin_reference providerEvent={}", asaasEvent);
            return Optional.empty();
        }
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("coinPackage", packageCode);
        return Optional.of(new WebhookPayload(
            "COINS_PURCHASED",
            textOrNull(payment, "id"),
            textOrNull(payment, "status"),
            userId,
            null,
            metadata
        ));
    }

    private Optional<WebhookPayload> translateSubscription(String asaasEvent, JsonNode subscription) {
        ExternalReference reference =
            parseExternalReference(asaasEvent, textOrNull(subscription, "externalReference"));
        if (reference == null) {
            return Optional.empty();
        }

        return Optional.of(new WebhookPayload(
            SUBSCRIPTION_EVENTS.get(asaasEvent),
            textOrNull(subscription, "id"),
            textOrNull(subscription, "status"),
            reference.userId(),
            reference.planId(),
            null
        ));
    }

    /** Falha na consulta ao link não derruba o webhook (Asaas reexecuta) — apenas loga e segue sem referência. */
    private String fetchExternalReference(String paymentLinkId) {
        try {
            AsaasPaymentLinkResponse link = asaasApi.getPaymentLink(paymentLinkId);
            return link == null ? null : link.externalReference();
        } catch (Exception e) {
            log.warn("event=asaas_webhook_link_lookup_failed paymentLinkId={}", paymentLinkId);
            return null;
        }
    }

    /**
     * Formato esperado: "<userUuid>|<planId>" ou "<userUuid>|<planId>|<couponCode>" (cupom opcional).
     * Retorna null (evento ignorado) se ausente ou malformado.
     */
    private ExternalReference parseExternalReference(String asaasEvent, String externalReference) {
        if (externalReference == null || externalReference.isBlank()) {
            log.warn("event=asaas_webhook_missing_reference providerEvent={}", asaasEvent);
            return null;
        }
        String[] parts = externalReference.split("\\|", 3);
        if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            log.warn("event=asaas_webhook_invalid_reference providerEvent={}", asaasEvent);
            return null;
        }
        String couponCode = parts.length == 3 && !parts[2].isBlank() ? parts[2].trim() : null;
        return new ExternalReference(parts[0].trim(), parts[1].trim(), couponCode);
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.path(field);
        if (value == null || value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private record ExternalReference(String userId, String planId, String couponCode) {}
}
