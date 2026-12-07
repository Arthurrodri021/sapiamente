package com.platform.shared.payment.googleplay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;

/**
 * Recorte do recurso SubscriptionPurchaseV2 (purchases.subscriptionsv2.get) com os campos que o
 * backend usa. Campos desconhecidos são ignorados.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GooglePlaySubscription(
    String subscriptionState,
    String acknowledgementState,
    String latestOrderId,
    String linkedPurchaseToken,
    ExternalAccountIdentifiers externalAccountIdentifiers,
    Object testPurchase,
    List<LineItem> lineItems
) {

    public static final String STATE_PENDING = "SUBSCRIPTION_STATE_PENDING";
    public static final String STATE_ACTIVE = "SUBSCRIPTION_STATE_ACTIVE";
    public static final String STATE_PAUSED = "SUBSCRIPTION_STATE_PAUSED";
    public static final String STATE_IN_GRACE_PERIOD = "SUBSCRIPTION_STATE_IN_GRACE_PERIOD";
    public static final String STATE_ON_HOLD = "SUBSCRIPTION_STATE_ON_HOLD";
    public static final String STATE_CANCELED = "SUBSCRIPTION_STATE_CANCELED";
    public static final String STATE_EXPIRED = "SUBSCRIPTION_STATE_EXPIRED";
    public static final String STATE_PENDING_PURCHASE_CANCELED = "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED";

    public static final String ACK_PENDING = "ACKNOWLEDGEMENT_STATE_PENDING";

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExternalAccountIdentifiers(String obfuscatedExternalAccountId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LineItem(String productId, Instant expiryTime) {}

    /** Produto da assinatura (a API devolve um item por produto; usamos um produto por compra). */
    public String productId() {
        return lineItems == null || lineItems.isEmpty() ? null : lineItems.get(0).productId();
    }

    /** Maior data de expiração entre os itens (inclui o período de carência quando houver). */
    public Instant expiryTime() {
        if (lineItems == null) {
            return null;
        }
        return lineItems.stream()
            .map(LineItem::expiryTime)
            .filter(java.util.Objects::nonNull)
            .max(Instant::compareTo)
            .orElse(null);
    }

    public String obfuscatedAccountId() {
        return externalAccountIdentifiers == null ? null : externalAccountIdentifiers.obfuscatedExternalAccountId();
    }

    public boolean isTestPurchase() {
        return testPurchase != null;
    }

    public boolean needsAcknowledgement() {
        return ACK_PENDING.equals(acknowledgementState);
    }

    /** Estados em que o usuário tem direito ao Premium (cancelado = não renova, mas vale até vencer). */
    public boolean grantsAccess() {
        return STATE_ACTIVE.equals(subscriptionState)
            || STATE_IN_GRACE_PERIOD.equals(subscriptionState)
            || STATE_CANCELED.equals(subscriptionState);
    }
}
