package com.platform.modules.billing;

import com.platform.modules.billing.entity.GooglePlayPurchase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GooglePlayPurchaseRepository extends JpaRepository<GooglePlayPurchase, UUID> {

    Optional<GooglePlayPurchase> findByPurchaseToken(String purchaseToken);

    /**
     * Compras cujo vencimento está perto (ou acabou de passar): renovações que talvez não tenham
     * chegado pela notificação em tempo real e precisam ser conferidas na API.
     */
    @Query("SELECT p FROM GooglePlayPurchase p WHERE p.expiresAt BETWEEN :from AND :to "
         + "AND p.state NOT IN ('SUBSCRIPTION_STATE_EXPIRED', 'SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED', 'REVOKED')")
    List<GooglePlayPurchase> findExpiringBetween(@Param("from") Instant from, @Param("to") Instant to);
}
