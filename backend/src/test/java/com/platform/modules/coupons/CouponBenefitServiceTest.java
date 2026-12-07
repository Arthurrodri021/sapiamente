package com.platform.modules.coupons;

import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.coupons.dto.CouponRedeemResponse;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.coupons.entity.CouponType;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponBenefitServiceTest {

    @Mock CouponService couponService;
    @Mock UserRepository userRepository;
    @Mock UserProgressRepository progressRepository;
    @Mock CoinService coinService;
    @Mock HeartsService heartsService;
    @Mock PlanResolverService planResolver;
    @Mock SubscriptionRepository subscriptionRepository;
    @InjectMocks CouponBenefitService service;

    private final UUID userId = UUID.randomUUID();
    private User user;
    private UserProgress progress;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).email("a@b.com").name("A").build();
        progress = UserProgress.builder().user(user).build();
        lenient().when(userRepository.findByEmail("a@b.com")).thenReturn(Optional.of(user));
        lenient().when(progressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
    }

    private Coupon coupon(CouponType type, int value) {
        Coupon c = Coupon.builder().id(UUID.randomUUID()).code("CUPOM").type(type).benefitValue(value)
            .maxUses(10).validUntil(LocalDate.now().plusDays(5)).build();
        when(couponService.validateAny("cupom", userId)).thenReturn(c);
        return c;
    }

    @Test
    void coins_creditsLedgerAndRecordsUse() {
        Coupon c = coupon(CouponType.COINS, 100);

        CouponRedeemResponse r = service.redeem("a@b.com", "cupom");

        verify(coinService).credit(progress, 100, CoinService.TYPE_COUPON, "coupon:CUPOM");
        verify(couponService).recordUse(c, userId, "BENEFIT:COINS");
        assertThat(r.message()).contains("100 moedas");
    }

    @Test
    void discountCoupon_isRejectedWithoutSideEffects() {
        coupon(CouponType.DISCOUNT, 10);
        assertThatThrownBy(() -> service.redeem("a@b.com", "cupom")).isInstanceOf(BusinessException.class);
        verify(couponService, never()).recordUse(any(), any(), any());
    }

    @Test
    void hearts_free_addsHearts() {
        coupon(CouponType.HEARTS, 3);
        when(planResolver.isPremium(userId)).thenReturn(false);

        service.redeem("a@b.com", "cupom");

        verify(heartsService).addPurchased(userId, progress, 3);
    }

    @Test
    void hearts_premium_isRejected() {
        coupon(CouponType.HEARTS, 3);
        when(planResolver.isPremium(userId)).thenReturn(true);

        assertThatThrownBy(() -> service.redeem("a@b.com", "cupom")).isInstanceOf(BusinessException.class);
        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
        verify(couponService, never()).recordUse(any(), any(), any());
    }

    @Test
    void freeSimulado_addsVouchers() {
        coupon(CouponType.FREE_SIMULADO, 2);
        int before = progress.getFreeSimuladoVouchers();

        service.redeem("a@b.com", "cupom");

        assertThat(progress.getFreeSimuladoVouchers()).isEqualTo(before + 2);
        verify(progressRepository).save(progress);
    }

    @Test
    void premiumDays_withoutSubscription_createsCourtesySubscription() {
        coupon(CouponType.PREMIUM_DAYS, 7);
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.empty());

        CouponRedeemResponse r = service.redeem("a@b.com", "cupom");

        ArgumentCaptor<Subscription> cap = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(cap.capture());
        assertThat(cap.getValue().getProvider()).isEqualTo("COUPON");
        assertThat(cap.getValue().getPlanId()).isEqualTo("premium-monthly");
        Instant expected = Instant.now().plus(7, ChronoUnit.DAYS);
        assertThat(cap.getValue().getExpiresAt())
            .isBetween(expected.minusSeconds(60), expected.plusSeconds(60));
        assertThat(r.premiumUntil()).isEqualTo(cap.getValue().getExpiresAt());
    }

    @Test
    void premiumDays_extendsExistingCourtesyFromItsEnd() {
        coupon(CouponType.PREMIUM_DAYS, 7);
        Instant end = Instant.now().plus(10, ChronoUnit.DAYS);
        Subscription current = Subscription.builder().user(user).planId("premium-monthly")
            .provider("COUPON").status("ACTIVE").expiresAt(end).build();
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.of(current));

        CouponRedeemResponse r = service.redeem("a@b.com", "cupom");

        assertThat(current.getStatus()).isEqualTo("INACTIVE"); // substituída, não cancelada
        assertThat(r.premiumUntil()).isEqualTo(end.plus(7, ChronoUnit.DAYS));
    }

    @Test
    void premiumDays_paidSubscription_isRejected() {
        coupon(CouponType.PREMIUM_DAYS, 7);
        Subscription paid = Subscription.builder().user(user).planId("premium-monthly")
            .provider("ASAAS").status("ACTIVE").expiresAt(Instant.now().plus(20, ChronoUnit.DAYS)).build();
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service.redeem("a@b.com", "cupom")).isInstanceOf(BusinessException.class);
        verify(couponService, never()).recordUse(any(), any(), any());
    }
}
