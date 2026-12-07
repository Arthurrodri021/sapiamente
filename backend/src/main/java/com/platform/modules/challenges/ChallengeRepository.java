package com.platform.modules.challenges;

import com.platform.modules.challenges.entity.Challenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ChallengeRepository extends JpaRepository<Challenge, UUID> {
    Optional<Challenge> findByCode(String code);
    boolean existsByCode(String code);
    boolean existsByCodeAndIdNot(String code, UUID id);
    List<Challenge> findAllByOrderByCreatedAtDesc();
    List<Challenge> findByActiveOrderByCreatedAtDesc(boolean active);

    /** Metas ativas cuja janela inclui `today` (start/end nulos = sem limite) — visão do aluno. */
    @Query("SELECT c FROM Challenge c WHERE c.active = true "
        + "AND (c.startsAt IS NULL OR c.startsAt <= :today) "
        + "AND (c.endsAt IS NULL OR c.endsAt >= :today) "
        + "ORDER BY c.scope ASC, c.createdAt ASC")
    List<Challenge> findActiveValidOn(@Param("today") LocalDate today);

    /** Metas ativas de um `goalType` cuja janela inclui `today` — usado pelo motor de progresso. */
    @Query("SELECT c FROM Challenge c WHERE c.active = true AND c.goalType = :goalType "
        + "AND (c.startsAt IS NULL OR c.startsAt <= :today) "
        + "AND (c.endsAt IS NULL OR c.endsAt >= :today)")
    List<Challenge> findActiveValidByGoalType(@Param("goalType") String goalType, @Param("today") LocalDate today);
}
