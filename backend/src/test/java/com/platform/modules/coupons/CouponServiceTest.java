package com.platform.modules.coupons;

import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.coupons.entity.CouponRedemption;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock CouponRepository couponRepository;
    @Mock CouponRedemptionRepository redemptionRepository;
    @Mock UserRepository userRepository;
    @InjectMocks CouponService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID couponId = UUID.randomUUID();

    private Coupon valid() {
        return Coupon.builder().id(couponId).code("BEMVINDO10").discountPct(10)
            .maxUses(100).usedCount(5).validUntil(LocalDate.now().plusDays(10)).build();
    }

    @Test
    void validate_normalizesCodeAndReturnsCoupon() {
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(valid()));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(false);

        assertThat(service.validate(" bemvindo10 ", userId).getCode()).isEqualTo("BEMVINDO10");
    }

    @Test
    void validate_benefitCoupon_isRejectedForCheckout_butValidateAnyAccepts() {
        Coupon c = valid();
        c.setType(com.platform.modules.coupons.entity.CouponType.COINS);
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(false);

        assertThatThrownBy(() -> service.validate("bemvindo10", userId)).isInstanceOf(BusinessException.class);
        assertThat(service.validateAny("bemvindo10", userId)).isSameAs(c);
    }

    @Test
    void validate_unknown_throwsNotFound() {
        when(couponRepository.findByCode("XPTO")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.validate("xpto", userId)).isInstanceOf(BusinessException.class);
    }

    @Test
    void validate_expired_throwsBadRequest() {
        Coupon c = valid();
        // minusDays(2): buffer para não flakar na fronteira de data (fuso do teste vs. fuso de negócio do service).
        c.setValidUntil(LocalDate.now().minusDays(2));
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        assertThatThrownBy(() -> service.validate("BEMVINDO10", userId))
            .isInstanceOf(BusinessException.class).hasMessageContaining("expirado");
    }

    @Test
    void validate_exhausted_throwsConflict() {
        Coupon c = valid();
        c.setUsedCount(100); // == maxUses
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        assertThatThrownBy(() -> service.validate("BEMVINDO10", userId))
            .isInstanceOf(BusinessException.class).hasMessageContaining("esgotado");
    }

    @Test
    void validate_alreadyRedeemedByUser_throwsConflict() {
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(valid()));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(true);
        assertThatThrownBy(() -> service.validate("BEMVINDO10", userId))
            .isInstanceOf(BusinessException.class).hasMessageContaining("já utilizou");
    }

    @Test
    void redeem_incrementsUsedCountAndWritesLedger() {
        Coupon c = valid();
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(false);
        when(userRepository.getReferenceById(userId)).thenReturn(User.builder().id(userId).build());

        service.redeem("BEMVINDO10", userId, "premium-monthly");

        assertThat(c.getUsedCount()).isEqualTo(6);
        verify(couponRepository).save(c);
        ArgumentCaptor<CouponRedemption> captor = ArgumentCaptor.forClass(CouponRedemption.class);
        verify(redemptionRepository).save(captor.capture());
        assertThat(captor.getValue().getPlanId()).isEqualTo("premium-monthly");
    }

    @Test
    void applyDiscount_computesPercentOff() {
        Coupon c = valid(); // 10%
        assertThat(service.applyDiscount(new BigDecimal("29.90"), c)).isEqualByComparingTo("26.91");
    }

    // ── redeemDeferred (webhook do gateway) ──────────────────────────────────────

    @Test
    void redeemDeferred_blankCode_noOp() {
        service.redeemDeferred("  ", userId, "premium-monthly");
        verifyNoInteractions(couponRepository, redemptionRepository, userRepository);
    }

    @Test
    void redeemDeferred_unknownCode_noOp() {
        when(couponRepository.findByCode("XPTO")).thenReturn(Optional.empty());
        service.redeemDeferred("xpto", userId, "premium-monthly");
        verify(redemptionRepository, never()).save(any());
    }

    @Test
    void redeemDeferred_alreadyRedeemed_isIdempotent() {
        Coupon c = valid();
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(true);

        service.redeemDeferred("BEMVINDO10", userId, "premium-monthly");

        assertThat(c.getUsedCount()).isEqualTo(5); // não incrementa
        verify(couponRepository, never()).save(any());
        verify(redemptionRepository, never()).save(any());
    }

    @Test
    void redeemDeferred_firstTime_incrementsAndWritesLedger() {
        Coupon c = valid();
        when(couponRepository.findByCode("BEMVINDO10")).thenReturn(Optional.of(c));
        when(redemptionRepository.existsByCouponIdAndUserId(couponId, userId)).thenReturn(false);
        when(userRepository.getReferenceById(userId)).thenReturn(User.builder().id(userId).build());

        service.redeemDeferred("BEMVINDO10", userId, "premium-monthly");

        assertThat(c.getUsedCount()).isEqualTo(6);
        verify(couponRepository).save(c);
        verify(redemptionRepository).save(any(CouponRedemption.class));
    }
}
