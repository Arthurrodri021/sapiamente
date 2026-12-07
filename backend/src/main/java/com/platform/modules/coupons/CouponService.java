package com.platform.modules.coupons;

import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.coupons.entity.CouponRedemption;
import com.platform.modules.coupons.entity.CouponType;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Validação e resgate de cupons de desconto.
 *
 * O resgate ({@link #redeem}) incrementa {@code used_count} e grava o ledger
 * {@code coupon_redemptions} (1 por par cupom+usuário). A aplicação do valor com desconto
 * na cobrança real do gateway ainda é TODO de produção (ver BillingService).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private static final ZoneId BR_ZONE = ZoneId.of("America/Sao_Paulo");

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final UserRepository userRepository;

    /**
     * Valida um cupom de DESCONTO para o checkout do plano. Lança {@link BusinessException} quando
     * inexistente (404), expirado (400), esgotado (409), já resgatado por este usuário (409) ou
     * quando o cupom concede benefício direto (400 — deve ser resgatado na Loja). Sem efeito colateral.
     */
    @Transactional(readOnly = true)
    public Coupon validate(String code, UUID userId) {
        Coupon coupon = validateAny(code, userId);
        if (coupon.getType() != CouponType.DISCOUNT) {
            throw BusinessException.badRequest(
                "Este cupom concede um benefício direto: resgate-o na área de cupons da Loja");
        }
        return coupon;
    }

    /** Mesmas validações de {@link #validate}, para qualquer tipo de cupom. Sem efeito colateral. */
    @Transactional(readOnly = true)
    public Coupon validateAny(String code, UUID userId) {
        Coupon coupon = couponRepository.findByCode(normalize(code))
            .orElseThrow(() -> BusinessException.notFound("Cupom"));

        if (coupon.getValidUntil().isBefore(LocalDate.now(BR_ZONE))) {
            throw BusinessException.badRequest("Cupom expirado");
        }
        if (coupon.getUsedCount() >= coupon.getMaxUses()) {
            throw BusinessException.conflict("Cupom esgotado");
        }
        if (redemptionRepository.existsByCouponIdAndUserId(coupon.getId(), userId)) {
            throw BusinessException.conflict("Você já utilizou este cupom");
        }
        return coupon;
    }

    /** Registra o uso (used_count + ledger) de um cupom já validado — usado pelo resgate de benefício. */
    @Transactional
    public void recordUse(Coupon coupon, UUID userId, String reference) {
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);
        redemptionRepository.save(CouponRedemption.builder()
            .coupon(coupon).user(userRepository.getReferenceById(userId)).planId(reference).build());
        log.info("event=coupon_redeemed code={} userId={} type={} used={}/{}",
            coupon.getCode(), userId, coupon.getType(), coupon.getUsedCount(), coupon.getMaxUses());
    }

    /**
     * Resgata o cupom: revalida, incrementa {@code used_count} e grava o ledger. A unicidade
     * (cupom, usuário) no banco garante atomicidade contra resgate concorrente do mesmo usuário.
     */
    @Transactional
    public Coupon redeem(String code, UUID userId, String planId) {
        Coupon coupon = validate(code, userId);
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);

        User userRef = userRepository.getReferenceById(userId);
        redemptionRepository.save(CouponRedemption.builder()
            .coupon(coupon).user(userRef).planId(planId).build());

        log.info("event=coupon_redeemed code={} userId={} planId={} used={}/{}",
            coupon.getCode(), userId, planId, coupon.getUsedCount(), coupon.getMaxUses());
        return coupon;
    }

    /**
     * Resgate diferido para o webhook do gateway (PAYMENT_CONFIRMED em produção). Best-effort e
     * idempotente: código ausente/cupom inexistente apenas loga; se o usuário já resgatou este
     * cupom, não duplica (webhooks são reentregues). Não lança — não deve derrubar o webhook.
     */
    @Transactional
    public void redeemDeferred(String code, UUID userId, String planId) {
        if (code == null || code.isBlank()) {
            return;
        }
        Coupon coupon = couponRepository.findByCode(normalize(code)).orElse(null);
        if (coupon == null) {
            log.warn("event=coupon_deferred_not_found code={} userId={}", code, userId);
            return;
        }
        if (redemptionRepository.existsByCouponIdAndUserId(coupon.getId(), userId)) {
            log.info("event=coupon_deferred_already_redeemed code={} userId={}", coupon.getCode(), userId);
            return;
        }
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);

        User userRef = userRepository.getReferenceById(userId);
        redemptionRepository.save(CouponRedemption.builder()
            .coupon(coupon).user(userRef).planId(planId).build());

        log.info("event=coupon_redeemed_deferred code={} userId={} planId={} used={}/{}",
            coupon.getCode(), userId, planId, coupon.getUsedCount(), coupon.getMaxUses());
    }

    /** Preço com o desconto do cupom aplicado (2 casas, HALF_UP). */
    public BigDecimal applyDiscount(BigDecimal base, Coupon coupon) {
        BigDecimal factor = BigDecimal.valueOf(100 - coupon.getDiscountPct());
        return base.multiply(factor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
