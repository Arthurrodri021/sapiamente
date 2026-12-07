package com.platform.shared.payment.asaas;

import com.platform.config.AsaasConfig;
import com.platform.modules.coupons.CouponService;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkRequest;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkResponse;
import com.platform.shared.payment.dto.CheckoutRequest;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AsaasPaymentProviderTest {

    @Mock AsaasApi asaasApi;
    @Mock UserRepository userRepository;
    @Mock PlanRepository planRepository;
    @Mock CouponService couponService;

    private AsaasPaymentProvider provider;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        AsaasConfig config = new AsaasConfig();
        config.setSuccessUrl("http://localhost:4200/planos?checkout=success");
        provider = new AsaasPaymentProvider(asaasApi, config, userRepository, planRepository, couponService);
    }

    private User user() {
        return User.builder().id(userId).email("ana@x.com").build();
    }

    private Plan plan(String id, String cycle, String price) {
        return Plan.builder()
            .id(id)
            .name("Premium")
            .billingCycle(cycle)
            .price(new BigDecimal(price))
            .active(true)
            .build();
    }

    // ---------- createCheckout ----------

    @Test
    void checkout_monthlyPlan_createsRecurrentMonthlyPaymentLink() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly"))
            .thenReturn(Optional.of(plan("premium-monthly", "MONTHLY", "29.90")));
        when(asaasApi.createPaymentLink(any()))
            .thenReturn(new AsaasPaymentLinkResponse("pl_1", "https://sandbox.asaas.com/c/abc123", null));

        CheckoutResponse response =
            provider.createCheckout("ana@x.com", new CheckoutRequest("premium-monthly", "ASAAS", null));

        assertThat(response.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/c/abc123");
        assertThat(response.provider()).isEqualTo("ASAAS");

        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi).createPaymentLink(captor.capture());
        AsaasPaymentLinkRequest sent = captor.getValue();
        assertThat(sent.billingType()).isEqualTo("UNDEFINED");
        assertThat(sent.chargeType()).isEqualTo("RECURRENT");
        assertThat(sent.subscriptionCycle()).isEqualTo("MONTHLY");
        assertThat(sent.value()).isEqualByComparingTo("29.90"); // preço vem do banco, não do request
        assertThat(sent.externalReference()).isEqualTo(userId + "|premium-monthly");
        assertThat(sent.dueDateLimitDays()).isEqualTo(3);
        assertThat(sent.callback().successUrl()).isEqualTo("http://localhost:4200/planos?checkout=success");
        assertThat(sent.callback().autoRedirect()).isTrue();
    }

    @Test
    void checkout_withCoupon_appliesDiscountAndCarriesCodeInExternalReference() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly"))
            .thenReturn(Optional.of(plan("premium-monthly", "MONTHLY", "29.90")));
        Coupon coupon = Coupon.builder().code("BEMVINDO10").discountPct(10).build();
        when(couponService.validate("bemvindo10", userId)).thenReturn(coupon);
        when(couponService.applyDiscount(new BigDecimal("29.90"), coupon)).thenReturn(new BigDecimal("26.91"));
        when(asaasApi.createPaymentLink(any()))
            .thenReturn(new AsaasPaymentLinkResponse("pl_1", "https://sandbox.asaas.com/c/abc123", null));

        provider.createCheckout("ana@x.com", new CheckoutRequest("premium-monthly", "ASAAS", "bemvindo10"));

        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi).createPaymentLink(captor.capture());
        AsaasPaymentLinkRequest sent = captor.getValue();
        assertThat(sent.value()).isEqualByComparingTo("26.91"); // valor com desconto vai ao gateway
        assertThat(sent.externalReference()).isEqualTo(userId + "|premium-monthly|BEMVINDO10");
    }

    @Test
    void checkout_callbackRejectedForMissingDomain_retriesWithoutCallback() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly"))
            .thenReturn(Optional.of(plan("premium-monthly", "MONTHLY", "29.90")));
        when(asaasApi.createPaymentLink(any()))
            .thenThrow(new AsaasCallbackNotAllowedException())
            .thenReturn(new AsaasPaymentLinkResponse("pl_1", "https://sandbox.asaas.com/c/abc123", null));

        CheckoutResponse response =
            provider.createCheckout("ana@x.com", new CheckoutRequest("premium-monthly", "ASAAS", null));

        assertThat(response.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/c/abc123");

        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi, times(2)).createPaymentLink(captor.capture());
        assertThat(captor.getAllValues().get(0).callback()).isNotNull(); // 1ª tentativa: com retorno automático
        assertThat(captor.getAllValues().get(1).callback()).isNull();    // retry: sem callback
        // O restante do contrato permanece igual no retry
        assertThat(captor.getAllValues().get(1).externalReference()).isEqualTo(userId + "|premium-monthly");
    }

    @Test
    void checkout_annualPlan_mapsCycleToYearly() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-annual"))
            .thenReturn(Optional.of(plan("premium-annual", "ANNUAL", "299.00")));
        when(asaasApi.createPaymentLink(any()))
            .thenReturn(new AsaasPaymentLinkResponse("pl_2", "https://sandbox.asaas.com/c/def456", null));

        provider.createCheckout("ana@x.com", new CheckoutRequest("premium-annual", "ASAAS", null));

        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi).createPaymentLink(captor.capture());
        assertThat(captor.getValue().subscriptionCycle()).isEqualTo("YEARLY");
        assertThat(captor.getValue().externalReference()).isEqualTo(userId + "|premium-annual");
    }

    @Test
    void checkout_freePlan_isRejectedWithoutCallingGateway() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("free")).thenReturn(Optional.of(plan("free", "NONE", "0")));

        assertThatThrownBy(() -> provider.createCheckout("ana@x.com", new CheckoutRequest("free", "ASAAS", null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Plano inválido");

        verifyNoInteractions(asaasApi);
    }

    @Test
    void checkout_unknownPlan_isRejected() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("nao-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> provider.createCheckout("ana@x.com", new CheckoutRequest("nao-existe", "ASAAS", null)))
            .isInstanceOf(BusinessException.class);

        verifyNoInteractions(asaasApi);
    }

    @Test
    void checkout_inactivePlan_isRejected() {
        Plan inactive = plan("premium-monthly", "MONTHLY", "29.90");
        inactive.setActive(false);
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() ->
                provider.createCheckout("ana@x.com", new CheckoutRequest("premium-monthly", "ASAAS", null)))
            .isInstanceOf(BusinessException.class);

        verifyNoInteractions(asaasApi);
    }

    @Test
    void checkout_unknownUser_isRejected() {
        when(userRepository.findByEmail("ghost@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                provider.createCheckout("ghost@x.com", new CheckoutRequest("premium-monthly", "ASAAS", null)))
            .isInstanceOf(BusinessException.class);

        verifyNoInteractions(asaasApi);
    }

    // ---------- createCoinCheckout ----------

    @Test
    void coinCheckout_createsDetachedPaymentLinkWithCoinsReference() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(asaasApi.createPaymentLink(any()))
            .thenReturn(new AsaasPaymentLinkResponse("pl_c", "https://sandbox.asaas.com/c/coins123", null));

        CheckoutResponse response =
            provider.createCoinCheckout("ana@x.com", "pack-m", "Pacote Médio", new BigDecimal("19.90"));

        assertThat(response.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/c/coins123");
        assertThat(response.provider()).isEqualTo("ASAAS");

        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi).createPaymentLink(captor.capture());
        AsaasPaymentLinkRequest sent = captor.getValue();
        assertThat(sent.chargeType()).isEqualTo("DETACHED");        // cobrança avulsa, não recorrente
        assertThat(sent.subscriptionCycle()).isNull();               // sem ciclo
        assertThat(sent.value()).isEqualByComparingTo("19.90");
        assertThat(sent.externalReference()).isEqualTo(userId + "|pack-m|COINS");
        assertThat(sent.callback().successUrl()).isEqualTo("http://localhost:4200/planos?checkout=success&coins=1");
        assertThat(sent.callback().autoRedirect()).isTrue();
        assertThat(sent.dueDateLimitDays()).isEqualTo(3);
    }

    @Test
    void coinCheckout_callbackRejected_retriesWithoutCallback() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(asaasApi.createPaymentLink(any()))
            .thenThrow(new AsaasCallbackNotAllowedException())
            .thenReturn(new AsaasPaymentLinkResponse("pl_c", "https://sandbox.asaas.com/c/coins123", null));

        CheckoutResponse response =
            provider.createCoinCheckout("ana@x.com", "pack-m", "Pacote Médio", new BigDecimal("19.90"));

        assertThat(response.checkoutUrl()).isEqualTo("https://sandbox.asaas.com/c/coins123");
        ArgumentCaptor<AsaasPaymentLinkRequest> captor = ArgumentCaptor.forClass(AsaasPaymentLinkRequest.class);
        verify(asaasApi, times(2)).createPaymentLink(captor.capture());
        assertThat(captor.getAllValues().get(0).callback()).isNotNull();
        assertThat(captor.getAllValues().get(1).callback()).isNull();
        assertThat(captor.getAllValues().get(1).externalReference()).isEqualTo(userId + "|pack-m|COINS");
    }

    // ---------- cancelSubscription ----------

    @Test
    void cancel_withProviderSubscriptionId_deletesSubscriptionOnGateway() {
        provider.cancelSubscription("ana@x.com", "sub_asaas_1");

        verify(asaasApi).deleteSubscription("sub_asaas_1");
    }

    @Test
    void cancel_withoutProviderSubscriptionId_skipsRemoteCall() {
        provider.cancelSubscription("ana@x.com", null);
        provider.cancelSubscription("ana@x.com", "  ");

        verifyNoInteractions(asaasApi);
    }

    @Test
    void cancel_remoteFailure_doesNotPropagate() {
        doThrow(BusinessException.badRequest("Não foi possível comunicar com o gateway de pagamento"))
            .when(asaasApi).deleteSubscription("sub_asaas_1");

        // Cancelamento local é soberano: a falha remota não pode impedir o cancelamento.
        assertThatCode(() -> provider.cancelSubscription("ana@x.com", "sub_asaas_1"))
            .doesNotThrowAnyException();
    }
}
