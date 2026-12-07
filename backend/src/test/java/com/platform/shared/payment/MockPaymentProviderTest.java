package com.platform.shared.payment;

import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class MockPaymentProviderTest {

    private final MockPaymentProvider provider = new MockPaymentProvider();

    @Test
    void createCheckout_returnsMockUrlBoundToUser() {
        CheckoutResponse response = provider.createCheckout("user-123",
            new CheckoutRequest("premium-monthly", "MOCK", null));

        assertThat(response.provider()).isEqualTo("MOCK");
        assertThat(response.checkoutUrl())
            .startsWith("https://mock-gateway.example/checkout/")
            .contains("user-123");
    }

    @Test
    void getSubscriptionStatus_alwaysReportsFreeActivePlan() {
        SubscriptionStatusResponse status = provider.getSubscriptionStatus("user-123");

        assertThat(status.planId()).isEqualTo("FREE");
        assertThat(status.status()).isEqualTo("ACTIVE");
        assertThat(status.subscriptionId()).isNull();
    }

    @Test
    void cancelAndWebhook_areNoOpsThatNeverThrow() {
        assertThatCode(() -> {
            provider.cancelSubscription("user-123", "sub-1");
            provider.handleWebhook(new WebhookPayload("PAYMENT_CONFIRMED", "prov-1", "ACTIVE", null, null, null));
        }).doesNotThrowAnyException();
        assertThat(provider.getSubscriptionStatus("user-123").planId()).isEqualTo("FREE"); // estado não muda
    }
}
