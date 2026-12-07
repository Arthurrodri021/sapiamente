package com.platform.shared.plan;

import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanResolverServiceTest {

    @Mock SubscriptionRepository subscriptionRepository;
    @InjectMocks PlanResolverService planResolverService;

    private final UUID userId = UUID.randomUUID();

    @Test
    void withoutSubscription_returnsFree() {
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.empty());

        assertThat(planResolverService.resolveActivePlanId(userId)).isEqualTo("free");
    }

    @Test
    void withActiveSubscription_returnsPlanId() {
        Subscription sub = Subscription.builder()
            .planId("premium-monthly")
            .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
            .build();
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.of(sub));

        assertThat(planResolverService.resolveActivePlanId(userId)).isEqualTo("premium-monthly");
    }

    @Test
    void withActiveSubscriptionWithoutExpiry_returnsPlanId() {
        Subscription sub = Subscription.builder().planId("premium-annual").build();
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.of(sub));

        assertThat(planResolverService.resolveActivePlanId(userId)).isEqualTo("premium-annual");
    }

    @Test
    void withExpiredSubscription_returnsFree() {
        Subscription sub = Subscription.builder()
            .planId("premium-monthly")
            .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS))
            .build();
        when(subscriptionRepository.findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, "ACTIVE"))
            .thenReturn(Optional.of(sub));

        assertThat(planResolverService.resolveActivePlanId(userId)).isEqualTo("free");
    }
}
