package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminCouponDtos.CouponResponse;
import com.platform.modules.admin.dto.AdminCouponDtos.CreateCouponRequest;
import com.platform.modules.coupons.CouponRepository;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCouponServiceTest {

    @Mock CouponRepository couponRepository;
    @InjectMocks AdminCouponService service;

    @Test
    void create_normalizesCodeAndPersists() {
        when(couponRepository.existsByCode("BEMVINDO10")).thenReturn(false);
        when(couponRepository.save(any(Coupon.class))).thenAnswer(i -> i.getArgument(0));

        CouponResponse resp = service.create(new CreateCouponRequest(
            "  bemvindo10 ", null, 10, 100, LocalDate.now().plusDays(30)));

        ArgumentCaptor<Coupon> captor = ArgumentCaptor.forClass(Coupon.class);
        verify(couponRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("BEMVINDO10");
        assertThat(captor.getValue().getUsedCount()).isZero();
        assertThat(resp.code()).isEqualTo("BEMVINDO10");
        assertThat(resp.discountPct()).isEqualTo(10);
    }

    @Test
    void create_coinsCoupon_storesBenefitAndZeroDiscount() {
        when(couponRepository.existsByCode("MOEDAS100")).thenReturn(false);
        when(couponRepository.save(any(Coupon.class))).thenAnswer(i -> i.getArgument(0));

        CouponResponse resp = service.create(new CreateCouponRequest(
            "moedas100", com.platform.modules.coupons.entity.CouponType.COINS, 100, 50,
            LocalDate.now().plusDays(30)));

        assertThat(resp.type()).isEqualTo(com.platform.modules.coupons.entity.CouponType.COINS);
        assertThat(resp.value()).isEqualTo(100);
        assertThat(resp.discountPct()).isZero();
    }

    @Test
    void create_discountOver100_throwsBadRequest() {
        when(couponRepository.existsByCode("X150")).thenReturn(false);
        assertThatThrownBy(() -> service.create(new CreateCouponRequest(
            "x150", null, 150, 5, LocalDate.now().plusDays(1))))
            .isInstanceOf(BusinessException.class);
        verify(couponRepository, never()).save(any());
    }

    @Test
    void create_duplicateCode_throwsConflict() {
        when(couponRepository.existsByCode("ENEM2026")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateCouponRequest(
            "enem2026", null, 25, 200, LocalDate.now().plusDays(10))))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("ENEM2026");
        verify(couponRepository, never()).save(any());
    }

    @Test
    void delete_existingCoupon_removes() {
        Coupon c = Coupon.builder().code("VOLTA15").discountPct(15).maxUses(50).validUntil(LocalDate.now()).build();
        when(couponRepository.findByCode("VOLTA15")).thenReturn(Optional.of(c));

        service.delete("volta15");

        verify(couponRepository).delete(c);
    }

    @Test
    void delete_unknownCode_throwsNotFound() {
        when(couponRepository.findByCode("XPTO")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete("xpto"))
            .isInstanceOf(BusinessException.class);
        verify(couponRepository, never()).delete(any());
    }

    @Test
    void list_mapsUsedCount() {
        Coupon c = Coupon.builder().code("X").discountPct(10).maxUses(5).usedCount(2)
            .validUntil(LocalDate.now()).build();
        when(couponRepository.findAllByOrderByCreatedAtDesc()).thenReturn(java.util.List.of(c));

        assertThat(service.list().get(0).used()).isEqualTo(2);
    }
}
