package com.platform.shared.payment.asaas;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsaasWebhookTranslatorTest {

    @Mock AsaasApi asaasApi;
    @InjectMocks AsaasWebhookTranslator translator;

    private final ObjectMapper mapper = new ObjectMapper();
    private final String userId = UUID.randomUUID().toString();
    private final String externalReference = userId + "|premium-monthly";

    private ObjectNode paymentEvent(String event) {
        ObjectNode body = mapper.createObjectNode();
        body.put("event", event);
        ObjectNode payment = body.putObject("payment");
        payment.put("id", "pay_1");
        payment.put("subscription", "sub_1");
        payment.put("externalReference", externalReference);
        payment.put("status", "CONFIRMED");
        return body;
    }

    private ObjectNode subscriptionEvent(String event) {
        ObjectNode body = mapper.createObjectNode();
        body.put("event", event);
        ObjectNode subscription = body.putObject("subscription");
        subscription.put("id", "sub_1");
        subscription.put("externalReference", externalReference);
        subscription.put("status", "INACTIVE");
        return body;
    }

    // ---------- mapeamento de eventos ----------

    @Test
    void paymentConfirmed_mapsToInternalPaymentConfirmed() {
        Optional<WebhookPayload> result = translator.translate(paymentEvent("PAYMENT_CONFIRMED"));

        assertThat(result).isPresent();
        WebhookPayload payload = result.get();
        assertThat(payload.event()).isEqualTo("PAYMENT_CONFIRMED");
        assertThat(payload.providerId()).isEqualTo("sub_1"); // assinatura tem prioridade sobre o pagamento
        assertThat(payload.userId()).isEqualTo(userId);
        assertThat(payload.planId()).isEqualTo("premium-monthly");
        assertThat(payload.status()).isEqualTo("CONFIRMED");
    }

    @Test
    void paymentReceived_mapsToInternalPaymentConfirmed() {
        assertThat(translator.translate(paymentEvent("PAYMENT_RECEIVED")))
            .hasValueSatisfying(p -> assertThat(p.event()).isEqualTo("PAYMENT_CONFIRMED"));
    }

    @Test
    void paymentOverdue_mapsToInternalPaymentFailed() {
        assertThat(translator.translate(paymentEvent("PAYMENT_OVERDUE")))
            .hasValueSatisfying(p -> assertThat(p.event()).isEqualTo("PAYMENT_FAILED"));
    }

    @Test
    void paymentRefunded_andChargeback_mapToSubscriptionCancelled() {
        assertThat(translator.translate(paymentEvent("PAYMENT_REFUNDED")))
            .hasValueSatisfying(p -> assertThat(p.event()).isEqualTo("SUBSCRIPTION_CANCELLED"));
        assertThat(translator.translate(paymentEvent("PAYMENT_CHARGEBACK_REQUESTED")))
            .hasValueSatisfying(p -> assertThat(p.event()).isEqualTo("SUBSCRIPTION_CANCELLED"));
    }

    @Test
    void subscriptionDeleted_andInactivated_mapToSubscriptionCancelled() {
        Optional<WebhookPayload> deleted = translator.translate(subscriptionEvent("SUBSCRIPTION_DELETED"));
        assertThat(deleted).hasValueSatisfying(p -> {
            assertThat(p.event()).isEqualTo("SUBSCRIPTION_CANCELLED");
            assertThat(p.providerId()).isEqualTo("sub_1");
            assertThat(p.userId()).isEqualTo(userId);
            assertThat(p.planId()).isEqualTo("premium-monthly");
        });

        assertThat(translator.translate(subscriptionEvent("SUBSCRIPTION_INACTIVATED")))
            .hasValueSatisfying(p -> assertThat(p.event()).isEqualTo("SUBSCRIPTION_CANCELLED"));
    }

    @Test
    void unknownEvent_isIgnored() {
        assertThat(translator.translate(paymentEvent("PAYMENT_CREATED"))).isEmpty();
        verifyNoInteractions(asaasApi);
    }

    @Test
    void missingEvent_isIgnored() {
        assertThat(translator.translate(mapper.createObjectNode())).isEmpty();
        assertThat(translator.translate(null)).isEmpty();
        verifyNoInteractions(asaasApi);
    }

    // ---------- providerId ----------

    @Test
    void payment_withoutSubscription_usesPaymentIdAsProviderId() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ((ObjectNode) body.path("payment")).remove("subscription");

        assertThat(translator.translate(body))
            .hasValueSatisfying(p -> assertThat(p.providerId()).isEqualTo("pay_1"));
    }

    // ---------- externalReference ----------

    @Test
    void payment_withoutExternalReference_fallsBackToPaymentLinkLookup() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ObjectNode payment = (ObjectNode) body.path("payment");
        payment.remove("externalReference");
        payment.put("paymentLink", "pl_1");
        when(asaasApi.getPaymentLink("pl_1"))
            .thenReturn(new AsaasPaymentLinkResponse("pl_1", "https://x", externalReference));

        assertThat(translator.translate(body)).hasValueSatisfying(p -> {
            assertThat(p.userId()).isEqualTo(userId);
            assertThat(p.planId()).isEqualTo("premium-monthly");
        });
    }

    @Test
    void payment_withoutAnyReference_isIgnored() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ((ObjectNode) body.path("payment")).remove("externalReference");

        assertThat(translator.translate(body)).isEmpty();
        verifyNoInteractions(asaasApi);
    }

    @Test
    void payment_linkLookupWithoutReference_isIgnored() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ObjectNode payment = (ObjectNode) body.path("payment");
        payment.remove("externalReference");
        payment.put("paymentLink", "pl_1");
        when(asaasApi.getPaymentLink("pl_1"))
            .thenReturn(new AsaasPaymentLinkResponse("pl_1", "https://x", null));

        assertThat(translator.translate(body)).isEmpty();
    }

    @Test
    void payment_linkLookupFailure_isIgnoredWithoutThrowing() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ObjectNode payment = (ObjectNode) body.path("payment");
        payment.remove("externalReference");
        payment.put("paymentLink", "pl_1");
        when(asaasApi.getPaymentLink("pl_1"))
            .thenThrow(BusinessException.badRequest("Não foi possível comunicar com o gateway de pagamento"));

        // Webhook nunca pode estourar 500: o Asaas reexecuta a fila.
        assertThat(translator.translate(body)).isEmpty();
    }

    @Test
    void malformedExternalReference_isIgnored() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ((ObjectNode) body.path("payment")).put("externalReference", "sem-pipe");

        assertThat(translator.translate(body)).isEmpty();
    }

    @Test
    void payment_withCouponInExternalReference_carriesCodeInMetadata() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ((ObjectNode) body.path("payment"))
            .put("externalReference", userId + "|premium-monthly|BEMVINDO10");

        assertThat(translator.translate(body)).hasValueSatisfying(p -> {
            assertThat(p.userId()).isEqualTo(userId);
            assertThat(p.planId()).isEqualTo("premium-monthly");
            assertThat(p.metadata()).containsEntry("couponCode", "BEMVINDO10");
        });
    }

    // ---------- compra de moedas (externalReference |COINS) ----------

    @Test
    void paymentConfirmed_withCoinsReference_mapsToCoinsPurchased() {
        ObjectNode body = paymentEvent("PAYMENT_CONFIRMED");
        ((ObjectNode) body.path("payment")).put("externalReference", userId + "|pack-m|COINS");

        assertThat(translator.translate(body)).hasValueSatisfying(p -> {
            assertThat(p.event()).isEqualTo("COINS_PURCHASED");
            assertThat(p.providerId()).isEqualTo("pay_1"); // id do pagamento (chave de idempotência)
            assertThat(p.userId()).isEqualTo(userId);
            assertThat(p.planId()).isNull();
            assertThat(p.metadata()).containsEntry("coinPackage", "pack-m");
        });
    }

    @Test
    void coinsReference_onNonConfirmationEvent_isIgnored() {
        // Overdue/refund/chargeback de compra de moedas não creditam nem debitam (MVP).
        ObjectNode refunded = paymentEvent("PAYMENT_REFUNDED");
        ((ObjectNode) refunded.path("payment")).put("externalReference", userId + "|pack-m|COINS");
        assertThat(translator.translate(refunded)).isEmpty();

        ObjectNode overdue = paymentEvent("PAYMENT_OVERDUE");
        ((ObjectNode) overdue.path("payment")).put("externalReference", userId + "|pack-m|COINS");
        assertThat(translator.translate(overdue)).isEmpty();
    }
}
