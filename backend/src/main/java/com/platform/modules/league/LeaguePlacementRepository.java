package com.platform.modules.league;

import com.platform.modules.league.entity.LeaguePlacement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaguePlacementRepository
        extends JpaRepository<LeaguePlacement, LeaguePlacement.Key> {

    Optional<LeaguePlacement> findByUserIdAndCycle(UUID userId, String cycle);

    boolean existsByUserIdAndCycle(UUID userId, String cycle);

    /** Membros de uma sala específica (placar da divisão do usuário). */
    List<LeaguePlacement> findByCycleAndTierAndCohort(String cycle, int tier, int cohort);

    /** Todas as alocações de um ciclo (usado pelo fechamento semanal). */
    List<LeaguePlacement> findByCycle(String cycle);

    /** Maior número de sala já aberto em (tier, cycle) — null se ainda não há sala. */
    @Query("select max(p.cohort) from LeaguePlacement p where p.cycle = ?1 and p.tier = ?2")
    Integer findMaxCohort(String cycle, int tier);

    /** Quantos já estão numa sala (para saber se ainda cabe alguém). */
    long countByCycleAndTierAndCohort(String cycle, int tier, int cohort);
}
