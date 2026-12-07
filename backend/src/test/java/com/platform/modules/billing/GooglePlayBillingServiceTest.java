package com.platform.modules.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.platform.config.GooglePlayConfig;
import com.platform.modules.billing.entity.GooglePlayPurchase;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.dto.GooglePlayVerifyRequest;
import com.platform.shared.payment.googleplay.GooglePlayApi;
import com.platform.shared.payment.googleplay.GooglePlayApiException;
import com.platform.shared.payment.googleplay.GooglePlaySubscription;
import com.platform.shared.payment.googleplay.GooglePlaySubscription.ExternalAccountIdentifiers;
import com.platform.shared.payment.googleplay.GooglePlaySubscription.LineItem;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.platform.shared.payment.googleplay.GooglePlaySubscription.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GooglePlayBillingServiceTest {

    private static final String TOKEN = "tok-123";
    private static final String PRODUCT = "premium_mensal";
    private static final String EMAIL = "ana@x.com";

    @Mock GooglePlayApi api;
    @Mock GooglePlayPurchaseRepository purchaseRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock PlanRepository planRepository;
    @Mock UserRepository userRepository;
    @Mock EmailProvider emailProvider;
    @Mock BillingService billingService;
    @Mock Environment environment;

    private final ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();
    private final GooglePlayConfig config = new GooglePlayConfig();
    private GooglePlayBillingService service;

    private final UUID userId = UUID.randomUUID();
    private final User user = User.builder().id(userId).email(EMAIL).build();
    private final Plan plan = Plan.builder().id("premium-monthly").name("Premium Mensal")
        .billingCycle("MONTHLY").googleProductId(PRODUCT).build();
    private final Instant expiry = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @BeforeEach
    void setUp() {
        config.setServiceAccountJson("{\"client_email\":\"x\"}");
        config.setRtdnToken("segredo");
        service = new GooglePlayBillingService(config, api, purchaseRepository, subscriptionRepository,
            planRepository, userRepository, emailProvider, billingService, objectMapper, environment);
        lenient().when(subscriptionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(purchaseRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(planRepository.findByGoogleProductId(PRODUCT)).thenReturn(Optional.of(plan));
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private GooglePlaySubscription gp(String state, String ack, String accountId, String linkedToken) {
        return new GooglePlaySubscription(state, ack, "GPA.1", linkedToken,
            new ExternalAccountIdentifiers(accountId), null, List.of(new LineItem(PRODUCT, expiry)));
    }

    private GooglePlaySubscription active(String ack) {
        return gp(STATE_ACTIVE, ack, userId.toString(), null);
    }

    private JsonNode push(String json) {
        String data = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return objectMapper.createObjectNode().set("message", objectMapper.createObjectNode().put("data", data));
    }

    private Subscription savedSubscription() {
        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    // ---------- verify ----------

    @Test
    void verify_activePurchase_createsGooglePlaySubscriptionWithGoogleExpiry_acknowledgesAndEmails() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenReturn(active(ACK_PENDING));

        service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN));

        Subscription sub = savedSubscription();
        assertThat(sub.getProvider()).isEqualTo("GOOGLE_PLAY");
        assertThat(sub.getProviderSubscriptionId()).isEqualTo(TOKEN);
        assertThat(sub.getStatus()).isEqualTo("ACTIVE");
        assertThat(sub.getPlanId()).isEqualTo("premium-monthly");
        assertThat(sub.getExpiresAt()).isEqualTo(expiry);
        verify(api).acknowledgeSubscription(PRODUCT, TOKEN);
        verify(emailProvider).sendSubscriptionActivated(EMAIL, "Premium Mensal");
        verify(billingService).getSubscriptionStatus(EMAIL);
    }

    @Test
    void verify_sameTokenAgain_isIdempotent_noNewSubscriptionNoEmailNoAck() {
        Subscription existing = Subscription.builder().id(UUID.randomUUID()).user(user)
            .planId("premium-monthly").provider("GOOGLE_PLAY").status("ACTIVE").build();
        GooglePlayPurchase purchase = GooglePlayPurchase.builder().user(user).purchaseToken(TOKEN)
            .subscription(existing).build();
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.of(purchase));
        when(api.getSubscription(TOKEN)).thenReturn(active("ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"));

        service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN));

        assertThat(savedSubscription()).isSameAs(existing);
        verify(api, never()).acknowledgeSubscription(any(), any());
        verify(emailProvider, never()).sendSubscriptionActivated(any(), any());
        assertThat(purchase.isAcknowledged()).isTrue();
    }

    @Test
    void verify_tokenAlreadyLinkedToAnotherUser_isForbidden() {
        User other = User.builder().id(UUID.randomUUID()).email("outro@x.com").build();
        when(purchaseRepository.findByPurchaseToken(TOKEN))
            .thenReturn(Optional.of(GooglePlayPurchase.builder().user(other).purchaseToken(TOKEN).build()));

        assertThatThrownBy(() -> service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("outra conta");
        verify(api, never()).getSubscription(any());
    }

    @Test
    void verify_purchaseMadeByAnotherAccount_isForbidden() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenReturn(gp(STATE_ACTIVE, ACK_PENDING, UUID.randomUUID().toString(), null));

        assertThatThrownBy(() -> service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("outra conta");
        verify(subscriptionRepository, never()).save(any());
    }

    @Test
    void verify_productDifferentFromPurchase_isRejected() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenReturn(active(ACK_PENDING));

        assertThatThrownBy(() -> service.verify(EMAIL, new GooglePlayVerifyRequest("premium_anual", TOKEN)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("produto");
        verify(subscriptionRepository, never()).save(any());
    }

    @Test
    void verify_tokenUnknownToGoogle_isRejected() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenThrow(new GooglePlayApiException("nope", 404));

        assertThatThrownBy(() -> service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("não reconhecida");
    }

    @Test
    void verify_integrationDisabled_isRejectedWithoutCallingGoogle() {
        config.setServiceAccountJson("");

        assertThatThrownBy(() -> service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("indisponíveis");
        verifyNoInteractions(api);
    }

    @Test
    void verify_pendingPayment_registersPurchaseButGrantsNothing() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenReturn(gp(STATE_PENDING, ACK_PENDING, userId.toString(), null));

        service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN));

        verify(subscriptionRepository, never()).save(any());
        verify(purchaseRepository).save(any());
        verify(api, never()).acknowledgeSubscription(any(), any());
    }

    @Test
    void verify_planChange_endsTheSubscriptionOfTheOldToken() {
        Subscription old = Subscription.builder().id(UUID.randomUUID()).user(user)
            .planId("premium-monthly").provider("GOOGLE_PLAY").status("ACTIVE").build();
        when(purchaseRepository.findByPurchaseToken("tok-antigo"))
            .thenReturn(Optional.of(GooglePlayPurchase.builder().user(user).purchaseToken("tok-antigo").subscription(old).build()));
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(api.getSubscription(TOKEN)).thenReturn(gp(STATE_ACTIVE, ACK_PENDING, userId.toString(), "tok-antigo"));

        service.verify(EMAIL, new GooglePlayVerifyRequest(PRODUCT, TOKEN));

        assertThat(old.getStatus()).isEqualTo("INACTIVE");
    }

    // ---------- notificações em tempo real ----------

    @Test
    void notification_renewal_resyncsFromApi_evenWithoutPriorVerify() {
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.empty());
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(api.getSubscription(TOKEN)).thenReturn(active("ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"));

        service.handleNotification("segredo", push("""
            {"packageName":"com.sapiamente.sapiamente_app",
             "subscriptionNotification":{"notificationType":2,"purchaseToken":"tok-123","subscriptionId":"premium_mensal"}}
            """));

        Subscription sub = savedSubscription();
        assertThat(sub.getStatus()).isEqualTo("ACTIVE");
        assertThat(sub.getExpiresAt()).isEqualTo(expiry);
        assertThat(sub.getUser()).isSameAs(user);
    }

    @Test
    void notification_expired_marksSubscriptionExpired() {
        Subscription existing = Subscription.builder().id(UUID.randomUUID()).user(user)
            .planId("premium-monthly").provider("GOOGLE_PLAY").status("ACTIVE").build();
        when(purchaseRepository.findByPurchaseToken(TOKEN))
            .thenReturn(Optional.of(GooglePlayPurchase.builder().user(user).purchaseToken(TOKEN).subscription(existing).build()));
        when(api.getSubscription(TOKEN)).thenReturn(gp(STATE_EXPIRED, "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED", userId.toString(), null));

        service.handleNotification("segredo", push("""
            {"packageName":"com.sapiamente.sapiamente_app",
             "subscriptionNotification":{"notificationType":13,"purchaseToken":"tok-123"}}
            """));

        assertThat(existing.getStatus()).isEqualTo("EXPIRED");
    }

    @Test
    void notification_refund_revokesPremiumImmediately() {
        Subscription existing = Subscription.builder().id(UUID.randomUUID()).user(user)
            .planId("premium-monthly").provider("GOOGLE_PLAY").status("ACTIVE").expiresAt(expiry).build();
        GooglePlayPurchase purchase = GooglePlayPurchase.builder().user(user).purchaseToken(TOKEN).subscription(existing).build();
        when(purchaseRepository.findByPurchaseToken(TOKEN)).thenReturn(Optional.of(purchase));

        service.handleNotification("segredo", push("""
            {"packageName":"com.sapiamente.sapiamente_app",
             "voidedPurchaseNotification":{"purchaseToken":"tok-123","orderId":"GPA.1","productType":1}}
            """));

        assertThat(existing.getStatus()).isEqualTo("CANCELLED");
        assertThat(existing.getCancelledAt()).isNotNull();
        assertThat(purchase.getState()).isEqualTo("REVOKED");
        verifyNoInteractions(api);
    }

    @Test
    void notification_wrongPushToken_isRejected() {
        assertThatThrownBy(() -> service.handleNotification("errado", push("{}")))
            .isInstanceOf(BusinessException.class);
        verifyNoInteractions(api);
    }

    @Test
    void notification_otherPackageOrTest_isIgnored() {
        service.handleNotification("segredo", push("{\"packageName\":\"com.outro.app\",\"subscriptionNotification\":{\"purchaseToken\":\"x\"}}"));
        service.handleNotification("segredo", push("{\"packageName\":\"com.sapiamente.sapiamente_app\",\"testNotification\":{\"version\":\"1.0\"}}"));

        verifyNoInteractions(api);
        verify(subscriptionRepository, never()).save(any());
    }

    @Test
    void notification_googleUnavailable_failsSoPubSubRetries() {
        when(api.getSubscription(TOKEN)).thenThrow(new GooglePlayApiException("down", 503));

        assertThatThrownBy(() -> service.handleNotification("segredo", push("""
            {"packageName":"com.sapiamente.sapiamente_app",
             "subscriptionNotification":{"notificationType":2,"purchaseToken":"tok-123"}}
            """))).isInstanceOf(BusinessException.class);
    }

    // ---------- mapeamento de estado ----------

    @Test
    void localStatus_keepsAccessWhileCanceledOrInGrace_andDropsItOnHold() {
        assertThat(GooglePlayBillingService.localStatus(STATE_ACTIVE)).isEqualTo("ACTIVE");
        assertThat(GooglePlayBillingService.localStatus(STATE_CANCELED)).isEqualTo("ACTIVE");
        assertThat(GooglePlayBillingService.localStatus(STATE_IN_GRACE_PERIOD)).isEqualTo("ACTIVE");
        assertThat(GooglePlayBillingService.localStatus(STATE_ON_HOLD)).isEqualTo("PAST_DUE");
        assertThat(GooglePlayBillingService.localStatus(STATE_PAUSED)).isEqualTo("PAST_DUE");
        assertThat(GooglePlayBillingService.localStatus(STATE_EXPIRED)).isEqualTo("EXPIRED");
        assertThat(GooglePlayBillingService.localStatus(STATE_PENDING)).isNull();
    }
}
