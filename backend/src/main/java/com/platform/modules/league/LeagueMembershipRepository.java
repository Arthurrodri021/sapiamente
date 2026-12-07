package com.platform.modules.league;

import com.platform.modules.league.entity.LeagueMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LeagueMembershipRepository extends JpaRepository<LeagueMembership, UUID> {

    List<LeagueMembership> findByTier(int tier);

    /** Idempotência do fechamento semanal: true se algum membro já recebeu o resultado deste ciclo. */
    boolean existsByLastResultCycle(String cycle);
}
