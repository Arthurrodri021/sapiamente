package com.platform.shared.plan;

import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Resolve o plano vigente do usuário a partir da assinatura ativa mais recente.
 * Sem assinatura ativa (ou expirada), o usuário está no plano gratuito.
 */
@Service
@RequiredArgsConstructor
public class PlanResolverService {

    public static final String FREE_PLAN_ID = "free";

    private final SubscriptionRepository subscriptionRepository;

    @Transactional(readOnly = true)
    public String resolveActivePlanId(UUID userId) {
        return subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE")
            .filter(s -> s.getExpiresAt() == null || s.getExpiresAt().isAfter(Instant.now()))
            .map(Subscription::getPlanId)
            .orElse(FREE_PLAN_ID);
    }

    /** True quando o usuário tem assinatura ativa (qualquer plano diferente do gratuito). */
    @Transactional(readOnly = true)
    public boolean isPremium(UUID userId) {
        return !FREE_PLAN_ID.equals(resolveActivePlanId(userId));
    }
}
