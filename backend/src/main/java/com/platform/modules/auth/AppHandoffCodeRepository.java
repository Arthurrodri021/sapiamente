package com.platform.modules.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface AppHandoffCodeRepository extends JpaRepository<AppHandoffCode, UUID> {

    Optional<AppHandoffCode> findByTokenHash(String tokenHash);

    /** Limpeza oportunista: remove códigos vencidos (vivem só minutos). */
    @Modifying
    @Query("DELETE FROM AppHandoffCode c WHERE c.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
