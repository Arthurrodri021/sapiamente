package com.platform.modules.roleta.repository;

import com.platform.modules.roleta.entity.RoletaTrilha;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RoletaTrilhaRepository extends JpaRepository<RoletaTrilha, UUID> {

    /** Roletas ativas para o player (ordenadas por posição). */
    List<RoletaTrilha> findByActiveTrueOrderByPositionAsc();

    /** Todas as roletas (inclusive inativas) para a listagem admin. */
    List<RoletaTrilha> findAllByOrderByPositionAscCreatedAtAsc();
}
