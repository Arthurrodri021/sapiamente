package com.platform.modules.rewards;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface UserActivityDayRepository extends JpaRepository<UserActivityDay, UUID> {

    List<UserActivityDay> findByUserIdAndActivityDateBetween(UUID userId, LocalDate from, LocalDate to);

    /** Registra o dia de acesso (idempotente: o UNIQUE (user_id, activity_date) absorve repetições). */
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO user_activity_days (user_id, activity_date) VALUES (:userId, :day) "
        + "ON CONFLICT (user_id, activity_date) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("userId") UUID userId, @Param("day") LocalDate day);

    /**
     * Marca a coleta do dia só se ainda não foi coletada. Retorna 0 quando já havia coletado — em
     * cliques duplos concorrentes, o 2º UPDATE espera o lock da linha e não casa mais o WHERE.
     */
    @Modifying
    @Query("UPDATE UserActivityDay d SET d.rewardClaimedAt = :now "
        + "WHERE d.userId = :userId AND d.activityDate = :day AND d.rewardClaimedAt IS NULL")
    int markClaimed(@Param("userId") UUID userId, @Param("day") LocalDate day, @Param("now") Instant now);
}
