package com.platform.modules.billing;

import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.PaymentProvider;
import com.platform.shared.payment.dto.SubscriptionStatusResponse;
import com.platform.shared.payment.dto.WebhookPayload;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingServiceTest {

    @Mock PaymentProvider paymentProvider;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock UserRepository userRepository;
    @Mock PlanRepository planRepository;
    @Mock EmailProvider emailProvider;
    @Mock com.platform.modules.coupons.CouponService couponService;
    @Mock org.springframework.core.env.Environment environment;
    @Mock CoinStoreService coinStoreService;
    @InjectMocks BillingService billingService;

    private final UUID userId = UUID.randomUUID();

    private Subscription subscriptionOf(String ownerEmail) {
        return Subscription.builder()
            .user(User.builder().email(ownerEmail).build())
            .planId("premium-monthly")
            .build();
    }

    private Subscription subscriptionOf(String ownerEmail, String providerSubscriptionId) {
        Subscription subscription = subscriptionOf(ownerEmail);
        subscription.setProviderSubscriptionId(providerSubscriptionId);
        return subscription;
    }

    private User webhookUser() {
        return User.builder().id(userId).email("ana@x.com").build();
    }

    private Plan monthlyPlan() {
        return Plan.builder().id("premium-monthly").name("Premium Mensal").billingCycle("MONTHLY").build();
    }

    private WebhookPayload payload(String event) {
        return new WebhookPayload(event, "prov-1", null, userId.toString(), "premium-monthly", null);
    }

    // ---------- cancelSubscription ----------

    @Test
    void cancel_byOwner_passesProviderSubscriptionIdToProviderAndMarksCancelled() {
        UUID id = UUID.randomUUID();
        Subscription sub = subscriptionOf("owner@x.com", "asaas_sub_1");
        when(subscriptionRepository.findById(id)).thenReturn(Optional.of(sub));

        billingService.cancelSubscription("owner@x.com", id.toString());

        // O provider recebe o id da assinatura NO GATEWAY, não o UUID interno.
        verify(paymentProvider).cancelSubscription("owner@x.com", "asaas_sub_1");
        verify(subscriptionRepository).save(sub);
        assertThat(sub.getStatus()).isEqualTo("CANCELLED");
        assertThat(sub.getCancelledAt()).isNotNull();
    }

    @Test
    void cancel_googlePlaySubscription_isRejected_mustBeCancelledInPlayStore() {
        UUID id = UUID.randomUUID();
        Subscription sub = subscriptionOf("owner@x.com", "play-token");
        sub.setProvider("GOOGLE_PLAY");
        when(subscriptionRepository.findById(id)).thenReturn(Optional.of(sub));

        assertThatThrownBy(() -> billingService.cancelSubscription("owner@x.com", id.toString()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Play Store");
        verify(paymentProvider, never()).cancelSubscription(any(), any());
        assertThat(sub.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void cancel_withoutProviderSubscriptionId_passesNullAndStillCancelsLocally() {
        UUID id = UUID.randomUUID();
        Subscription sub = subscriptionOf("owner@x.com"); // nunca pagou / mock => sem id no gateway
        when(subscriptionRepository.findById(id)).thenReturn(Optional.of(sub));

        billingService.cancelSubscription("owner@x.com", id.toString());

        verify(paymentProvider).cancelSubscription("owner@x.com", null);
        assertThat(sub.getStatus()).isEqualTo("CANCELLED");
    }

    @Test
    void cancel_byNonOwner_isForbidden_andDoesNotCallProvider() {
        UUID id = UUID.randomUUID();
        when(subscriptionRepository.findById(id)).thenReturn(Optional.of(subscriptionOf("owner@x.com")));

        assertThatThrownBy(() -> billingService.cancelSubscription("attacker@x.com", id.toString()))
            .isInstanceOf(BusinessException.class);

        verify(paymentProvider, never()).cancelSubscription(anyString(), anyString());
    }

    // ---------- webhook: compra de moedas ----------

    @Test
    void handleWebhook_coinsPurchased_delegatesCreditToCoinStore() {
        User user = webhookUser();
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("coinPackage", "pack-m");
        WebhookPayload payload = new WebhookPayload(
            "COINS_PURCHASED", "pay-1", "CONFIRMED", userId.toString(), null, metadata);

        billingService.handleWebhook(payload);

        verify(coinStoreService).creditFromWebhook(user, "pack-m", "pay-1");
    }

    @Test
    void cancel_missingSubscription_isNotFound() {
        UUID id = UUID.randomUUID();
        when(subscriptionRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> billingService.cancelSubscription("owner@x.com", id.toString()))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void cancel_invalidUuid_isNotFound() {
        assertThatThrownBy(() -> billingService.cancelSubscription("owner@x.com", "not-a-uuid"))
            .isInstanceOf(BusinessException.class);
        verifyNoInteractions(paymentProvider);
    }

    // ---------- getSubscriptionStatus (resolvido localmente, sem provider) ----------

    @Test
    void status_activeSubscription_returnsPlanCycleAndDates() {
        UUID subscriptionId = UUID.randomUUID();
        Instant startedAt = Instant.now().minusSeconds(86400);
        Instant expiresAt = Instant.now().plusSeconds(86400);
        Subscription active = Subscription.builder()
            .id(subscriptionId)
            .user(webhookUser())
            .planId("premium-monthly")
            .status("ACTIVE")
            .startedAt(startedAt)
            .expiresAt(expiresAt)
            .build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(active));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthlyPlan()));

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus("ana@x.com");

        assertThat(status.subscriptionId()).isEqualTo(subscriptionId.toString());
        assertThat(status.planId()).isEqualTo("premium-monthly");
        assertThat(status.billingCycle()).isEqualTo("MONTHLY");
        assertThat(status.status()).isEqualTo("ACTIVE");
        assertThat(status.startsAt()).isEqualTo(startedAt);
        assertThat(status.expiresAt()).isEqualTo(expiresAt);
        verifyNoInteractions(paymentProvider); // status NÃO consulta o gateway
    }

    @Test
    void status_pastDueSubscription_isExposedAsPastDue() {
        Subscription pastDue = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("PAST_DUE")
            .build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(pastDue));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthlyPlan()));

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus("ana@x.com");

        assertThat(status.status()).isEqualTo("PAST_DUE");
        assertThat(status.planId()).isEqualTo("premium-monthly");
    }

    @Test
    void status_withoutSubscription_returnsFreePlan() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus("ana@x.com");

        assertThat(status).isEqualTo(new SubscriptionStatusResponse(null, "free", "NONE", "NONE", null, null, null));
        verifyNoInteractions(paymentProvider, planRepository);
    }

    @Test
    void status_expiredSubscription_returnsFreePlan() {
        // Premium ACTIVE porém com expiresAt no passado → vale como free (volta ao plano gratuito).
        Subscription expired = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("ACTIVE")
            .startedAt(Instant.now().minusSeconds(2 * 86400))
            .expiresAt(Instant.now().minusSeconds(86400))
            .build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(expired));

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus("ana@x.com");

        assertThat(status).isEqualTo(new SubscriptionStatusResponse(null, "free", "NONE", "NONE", null, null, null));
    }

    @Test
    void status_latestSubscriptionCancelled_returnsFreePlan() {
        Subscription cancelled = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("CANCELLED")
            .build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(cancelled));

        SubscriptionStatusResponse status = billingService.getSubscriptionStatus("ana@x.com");

        assertThat(status.planId()).isEqualTo("free");
        assertThat(status.status()).isEqualTo("NONE");
    }

    // ---------- webhook: criação / ativação ----------

    @Test
    void webhook_subscriptionCreated_createsActiveSubscriptionWithExpiryFromPlanCycle() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthlyPlan()));
        when(subscriptionRepository.findTopByUserIdAndPlanIdOrderByCreatedAtDesc(userId, "premium-monthly"))
            .thenReturn(Optional.empty());

        billingService.handleWebhook(payload("SUBSCRIPTION_CREATED"));

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(captor.capture());
        Subscription saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getPlanId()).isEqualTo("premium-monthly");
        assertThat(saved.getProviderSubscriptionId()).isEqualTo("prov-1");
        assertThat(saved.getCancelledAt()).isNull();
        assertThat(saved.getExpiresAt()).isAfter(Instant.now()); // ciclo MONTHLY → ~30 dias
        verify(paymentProvider).handleWebhook(any(WebhookPayload.class)); // abstração preservada
        verify(emailProvider).sendSubscriptionActivated("ana@x.com", "Premium Mensal");
    }

    @Test
    void webhook_paymentConfirmed_twice_reactivatesExistingWithoutDuplicating() {
        Subscription existing = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("PAST_DUE")
            .cancelledAt(null)
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthlyPlan()));
        when(subscriptionRepository.findTopByUserIdAndPlanIdOrderByCreatedAtDesc(userId, "premium-monthly"))
            .thenReturn(Optional.of(existing));

        billingService.handleWebhook(payload("PAYMENT_CONFIRMED"));
        billingService.handleWebhook(payload("PAYMENT_CONFIRMED")); // reentrega do gateway

        // Idempotência: sempre a MESMA assinatura é atualizada — nenhuma nova é criada
        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(s -> assertThat(s).isSameAs(existing));
        assertThat(existing.getStatus()).isEqualTo("ACTIVE");
        assertThat(existing.getCancelledAt()).isNull();
        assertThat(existing.getExpiresAt()).isAfter(Instant.now());
        // E-mail de ativação sai só na transição PARA ACTIVE: 1x mesmo com a reentrega.
        verify(emailProvider, times(1)).sendSubscriptionActivated(eq("ana@x.com"), anyString());
    }

    @Test
    void webhook_subscriptionCreated_cancelledSubscriptionForSamePlan_isReactivated() {
        Subscription cancelled = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("CANCELLED")
            .cancelledAt(Instant.now().minusSeconds(3600))
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthlyPlan()));
        when(subscriptionRepository.findTopByUserIdAndPlanIdOrderByCreatedAtDesc(userId, "premium-monthly"))
            .thenReturn(Optional.of(cancelled));

        billingService.handleWebhook(payload("SUBSCRIPTION_CREATED"));

        assertThat(cancelled.getStatus()).isEqualTo("ACTIVE");
        assertThat(cancelled.getCancelledAt()).isNull();
        verify(subscriptionRepository).save(cancelled);
    }

    @Test
    void webhook_activation_unknownPlan_isIgnoredWithoutCreatingAnything() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.empty());

        assertThatCode(() -> billingService.handleWebhook(payload("PAYMENT_CONFIRMED")))
            .doesNotThrowAnyException();

        verify(subscriptionRepository, never()).save(any());
    }

    // ---------- webhook: PAYMENT_FAILED ----------

    @Test
    void webhook_paymentFailed_marksLatestSubscriptionPastDue() {
        Subscription active = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("ACTIVE")
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.of(active));

        billingService.handleWebhook(payload("PAYMENT_FAILED"));

        assertThat(active.getStatus()).isEqualTo("PAST_DUE");
        verify(subscriptionRepository).save(active);
    }

    @Test
    void webhook_paymentFailed_withoutSubscription_isIgnored() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.empty());

        assertThatCode(() -> billingService.handleWebhook(payload("PAYMENT_FAILED")))
            .doesNotThrowAnyException();

        verify(subscriptionRepository, never()).save(any());
    }

    // ---------- webhook: SUBSCRIPTION_CANCELLED ----------

    @Test
    void webhook_subscriptionCancelled_marksCancelledWithTimestamp() {
        Subscription active = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("ACTIVE")
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.of(active));

        billingService.handleWebhook(payload("SUBSCRIPTION_CANCELLED"));

        assertThat(active.getStatus()).isEqualTo("CANCELLED");
        assertThat(active.getCancelledAt()).isNotNull();
        verify(subscriptionRepository).save(active);
    }

    @Test
    void webhook_subscriptionCancelled_alreadyCancelled_isIdempotentNoOp() {
        Instant originalCancelledAt = Instant.now().minusSeconds(3600);
        Subscription cancelled = Subscription.builder()
            .id(UUID.randomUUID())
            .user(webhookUser())
            .planId("premium-monthly")
            .status("CANCELLED")
            .cancelledAt(originalCancelledAt)
            .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(webhookUser()));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.of(cancelled));

        assertThatCode(() -> billingService.handleWebhook(payload("SUBSCRIPTION_CANCELLED")))
            .doesNotThrowAnyException();

        assertThat(cancelled.getCancelledAt()).isEqualTo(originalCancelledAt);
        verify(subscriptionRepository, never()).save(any());
    }

    // ---------- webhook: payloads inválidos / eventos desconhecidos ----------

    @Test
    void webhook_unknownEvent_isLoggedAndIgnoredWithoutThrowing() {
        assertThatCode(() -> billingService.handleWebhook(payload("SOMETHING_UNEXPECTED")))
            .doesNotThrowAnyException();

        verifyNoInteractions(subscriptionRepository, userRepository, planRepository);
        verify(paymentProvider).handleWebhook(any(WebhookPayload.class));
    }

    @Test
    void webhook_missingEvent_isIgnoredWithoutThrowing() {
        assertThatCode(() -> billingService.handleWebhook(
                new WebhookPayload(null, "prov-1", null, userId.toString(), "premium-monthly", null)))
            .doesNotThrowAnyException();

        verifyNoInteractions(subscriptionRepository, userRepository, planRepository);
    }

    @Test
    void webhook_unknownUser_logsAndDoesNotCreateAnything() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatCode(() -> billingService.handleWebhook(payload("PAYMENT_CONFIRMED")))
            .doesNotThrowAnyException();

        verify(subscriptionRepository, never()).save(any());
        verifyNoInteractions(planRepository);
    }

    @Test
    void webhook_invalidUserId_doesNotThrowAndDoesNotTouchRepositories() {
        assertThatCode(() -> billingService.handleWebhook(
                new WebhookPayload("PAYMENT_CONFIRMED", "prov-1", null, "not-a-uuid", "premium-monthly", null)))
            .doesNotThrowAnyException();

        verifyNoInteractions(subscriptionRepository, planRepository);
        verify(userRepository, never()).findById(any());
    }
}
