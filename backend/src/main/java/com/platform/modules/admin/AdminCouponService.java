package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminCouponDtos.*;
import com.platform.modules.coupons.CouponRepository;
import com.platform.modules.coupons.entity.Coupon;
import com.platform.modules.coupons.entity.CouponType;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Administração de cupons (somente ADMIN): listar, criar e remover. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminCouponService {

    private final CouponRepository couponRepository;

    /** Teto de segurança da listagem (bounda a resposta; paginação completa é evolução futura). */
    private static final int MAX_ADMIN_LIST = 500;

    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        List<Coupon> coupons = couponRepository.findAllByOrderByCreatedAtDesc();
        if (coupons.size() > MAX_ADMIN_LIST) {
            log.warn("event=admin_list_truncated list=coupons total={} cap={}", coupons.size(), MAX_ADMIN_LIST);
            coupons = coupons.subList(0, MAX_ADMIN_LIST);
        }
        return coupons.stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public CouponResponse create(CreateCouponRequest req) {
        String code = req.code().trim().toUpperCase();
        if (couponRepository.existsByCode(code)) {
            throw BusinessException.conflict("Já existe um cupom com o código " + code);
        }
        CouponType type = req.type() == null ? CouponType.DISCOUNT : req.type();
        if (type == CouponType.DISCOUNT && req.value() > 100) {
            throw BusinessException.badRequest("Desconto deve estar entre 1 e 100%");
        }
        Coupon coupon = couponRepository.save(Coupon.builder()
            .code(code)
            .type(type)
            .benefitValue(req.value())
            .discountPct(type == CouponType.DISCOUNT ? req.value() : 0)
            .maxUses(req.maxUses())
            .validUntil(req.validUntil())
            .build());
        log.info("event=admin_coupon_created code={} type={} value={} maxUses={}",
            code, type, req.value(), req.maxUses());
        return toResponse(coupon);
    }

    @Transactional
    public void delete(String code) {
        Coupon coupon = couponRepository.findByCode(code.trim().toUpperCase())
            .orElseThrow(() -> BusinessException.notFound("Cupom"));
        couponRepository.delete(coupon);
        log.info("event=admin_coupon_deleted code={}", coupon.getCode());
    }

    private CouponResponse toResponse(Coupon c) {
        return new CouponResponse(c.getCode(), c.getType(), c.getBenefitValue(), c.getDiscountPct(), c.getMaxUses(), c.getUsedCount(), c.getValidUntil());
    }
}
