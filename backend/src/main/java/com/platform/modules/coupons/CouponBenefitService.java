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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Resgate, na Loja, de cupons com benefício direto (moedas, dias de Premium, corações,
 * simulados grátis). Cupons de DESCONTO não passam por aqui — são aplicados no checkout do plano.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponBenefitService {

    static final String PROVIDER_COUPON = "COUPON";
    static final String PREMIUM_PLAN_ID = "premium-monthly";

    private final CouponService couponService;
    private final UserRepository userRepository;
    private final UserProgressRepository progressRepository;
    private final CoinService coinService;
    private final HeartsService heartsService;
    private final PlanResolverService planResolver;
    private final SubscriptionRepository subscriptionRepository;

    @Transactional
    public CouponRedeemResponse redeem(String email, String code) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
        Coupon coupon = couponService.validateAny(code, user.getId());

        if (coupon.getType() == CouponType.DISCOUNT) {
            throw BusinessException.badRequest(
                "Este cupom é de desconto: aplique-o ao assinar um plano na Loja");
        }

        int value = coupon.getBenefitValue();
        UserProgress progress = progressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        String message;
        Instant premiumUntil = null;

        switch (coupon.getType()) {
            case COINS -> {
                coinService.credit(progress, value, CoinService.TYPE_COUPON, "coupon:" + coupon.getCode());
                progressRepository.save(progress);
                message = "+" + value + " moedas adicionadas ao seu saldo!";
            }
            case HEARTS -> {
                if (planResolver.isPremium(user.getId())) {
                    throw BusinessException.badRequest("Premium já tem corações ilimitados");
                }
                heartsService.addPurchased(user.getId(), progress, value);
                message = "+" + value + (value == 1 ? " coração adicionado!" : " corações adicionados!");
            }
            case FREE_SIMULADO -> {
                progress.setFreeSimuladoVouchers(progress.getFreeSimuladoVouchers() + value);
                progressRepository.save(progress);
                message = "+" + value + (value == 1 ? " simulado grátis!" : " simulados grátis!");
            }
            case PREMIUM_DAYS -> {
                premiumUntil = grantPremiumDays(user, value);
                message = "Premium liberado por " + value + (value == 1 ? " dia!" : " dias!");
            }
            default -> throw BusinessException.badRequest("Tipo de cupom não suportado");
        }

        couponService.recordUse(coupon, user.getId(), "BENEFIT:" + coupon.getType());
        log.info("event=coupon_benefit_granted userId={} code={} type={} value={}",
            user.getId(), coupon.getCode(), coupon.getType(), value);
        return new CouponRedeemResponse(coupon.getCode(), coupon.getType(), value, message, premiumUntil);
    }

    /**
     * Concede Premium por N dias. Se o usuário já tem Premium vindo de cortesia (COUPON/ADMIN) com
     * validade, estende a partir do fim atual; Premium de assinatura paga não é sobreposto.
     */
    private Instant grantPremiumDays(User user, int days) {
        Instant base = Instant.now();
        Subscription current = subscriptionRepository
            .findTopByUserIdAndStatusOrderByCreatedAtDesc(user.getId(), "ACTIVE")
            .filter(s -> !s.isExpired())
            .orElse(null);

        if (current != null) {
            boolean courtesy = PROVIDER_COUPON.equals(current.getProvider())
                || "ADMIN".equals(current.getProvider());
            if (!courtesy || current.getExpiresAt() == null) {
                throw BusinessException.conflict("Você já possui uma assinatura Premium ativa");
            }
            base = current.getExpiresAt();
            // Substituída pela cortesia estendida — não é cancelamento real (INACTIVE).
            current.setStatus("INACTIVE");
            subscriptionRepository.save(current);
        }

        Instant until = base.plus(days, ChronoUnit.DAYS);
        subscriptionRepository.save(Subscription.builder()
            .user(user)
            .planId(PREMIUM_PLAN_ID)
            .provider(PROVIDER_COUPON)
            .status("ACTIVE")
            .startedAt(Instant.now())
            .expiresAt(until)
            .build());
        return until;
    }
}
