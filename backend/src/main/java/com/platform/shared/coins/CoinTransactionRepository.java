package com.platform.shared.coins;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CoinTransactionRepository extends JpaRepository<CoinTransaction, UUID> {
    Page<CoinTransaction> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    /** Idempotência de crédito (ex.: webhook de compra): true se já existe lançamento com esta referência. */
    boolean existsByUserIdAndReference(UUID userId, String reference);

    /** Exclusão de conta: remove o ledger do usuário (FK NO ACTION — precede a deleção do usuário). */
    @Modifying
    @Query("delete from CoinTransaction c where c.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
