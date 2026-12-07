package com.platform.modules.billing.entity;

import com.platform.shared.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "subscription_id")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "plan_id", nullable = false)
    private String planId;

    @Column(nullable = false)
    @Builder.Default
    private String provider = "MOCK";

    @Column(name = "provider_subscription_id")
    private String providerSubscriptionId;

    @Column(nullable = false)
    @Builder.Default
    private String status = "ACTIVE";

    @Column(name = "started_at", nullable = false)
    @Builder.Default
    private Instant startedAt = Instant.now();

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Assinatura com validade vencida ({@code expiresAt} no passado). Uma assinatura expirada
     * não confere mais plano — equivale a não ter assinatura vigente (plano free). Mesma regra
     * aplicada pelo {@code PlanResolverService} ao resolver o plano ativo.
     */
    public boolean isExpired() {
        return expiresAt != null && !expiresAt.isAfter(Instant.now());
    }

    /**
     * Assinatura ainda em vigor: {@code ACTIVE} ou {@code PAST_DUE} (pagamento pendente) e não
     * vencida. {@code CANCELLED} (cancelamento real), {@code INACTIVE} (encerrada/substituída
     * pelo sistema ou pelo admin) e {@code EXPIRED} não conferem mais plano.
     */
    public boolean isCurrent() {
        return ("ACTIVE".equals(status) || "PAST_DUE".equals(status)) && !isExpired();
    }
}
