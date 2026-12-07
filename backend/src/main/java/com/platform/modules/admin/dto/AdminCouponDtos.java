package com.platform.modules.admin.dto;

import com.platform.modules.coupons.entity.CouponType;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** DTOs da administração de cupons de desconto. */
public final class AdminCouponDtos {

    private AdminCouponDtos() {}

    public record CouponResponse(
        String code,
        CouponType type,
        int value,
        int discountPct,
        int maxUses,
        int used,
        LocalDate validUntil
    ) {}

    /** Criação de cupom. O código é normalizado para maiúsculas/sem espaços no service. */
    public record CreateCouponRequest(
        @NotBlank @Size(min = 3, max = 40) String code,
        /** Tipo do benefício; ausente = DISCOUNT (compatibilidade). */
        CouponType type,
        /** % (1–100) para DISCOUNT; moedas/dias/corações/vouchers para os demais (>= 1). */
        @NotNull @Min(1) Integer value,
        @NotNull @Min(1) Integer maxUses,
        @NotNull @FutureOrPresent LocalDate validUntil
    ) {}
}
