package com.platform.modules.coupons.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Cupom de desconto gerido pelo admin. {@code usedCount} incrementa no resgate (checkout pendente). */
@Entity
@Table(name = "coupons")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "coupon_id")
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(name = "discount_pct", nullable = false)
    private int discountPct;

    /** DISCOUNT | COINS | PREMIUM_DAYS | HEARTS | FREE_SIMULADO (ver {@link CouponType}). */
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private CouponType type = CouponType.DISCOUNT;

    /** Valor do benefício conforme o tipo (% / moedas / dias / corações / vouchers). */
    @Column(name = "benefit_value", nullable = false)
    @Builder.Default
    private int benefitValue = 0;

    @Column(name = "max_uses", nullable = false)
    private int maxUses;

    @Column(name = "used_count", nullable = false)
    @Builder.Default
    private int usedCount = 0;

    /** Trava otimista (V101): resgates concorrentes não estouram {@code max_uses} por lost update. */
    @Version
    @Column(name = "version")
    private Long version;

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
