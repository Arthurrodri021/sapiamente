package com.platform.modules.billing;

import com.platform.modules.billing.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    Optional<Subscription> findTopByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, String status);

    Optional<Subscription> findTopByUserIdAndPlanIdOrderByCreatedAtDesc(UUID userId, String planId);

    Optional<Subscription> findTopByUserIdOrderByCreatedAtDesc(UUID userId);

    /** Assinaturas do usuário em qualquer dos status informados (ex.: todas as vigentes). */
    List<Subscription> findByUserIdAndStatusIn(UUID userId, java.util.Collection<String> statuses);

    /** Assinaturas por status (dashboard admin: ativas por plano + receita estimada). */
    List<Subscription> findByStatus(String status);

    /**
     * Marca como {@code EXPIRED} as assinaturas {@code ACTIVE} cuja validade já venceu.
     * Mantém o banco consistente com o {@code PlanResolverService} (que já reverte no
     * read-time). Retorna a quantidade de linhas afetadas. Só toca em {@code ACTIVE} —
     * {@code PAST_DUE}/{@code CANCELLED} não são alteradas.
     */
    @Modifying
    @Query("UPDATE Subscription s SET s.status = 'EXPIRED', s.updatedAt = :now " +
           "WHERE s.status = 'ACTIVE' AND s.expiresAt IS NOT NULL AND s.expiresAt < :now")
    int expireActiveSubscriptionsPast(@Param("now") Instant now);
}
