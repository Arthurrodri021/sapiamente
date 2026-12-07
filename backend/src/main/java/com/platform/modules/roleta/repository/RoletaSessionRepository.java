package com.platform.modules.roleta.repository;

import com.platform.modules.roleta.entity.RoletaSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoletaSessionRepository extends JpaRepository<RoletaSession, UUID> {

    Optional<RoletaSession> findByUserIdAndTrilhaIdAndStatus(UUID userId, String trilhaId, String status);

    /** Sessões de um usuário num status (ex.: FINISHED) — base da evolução da roleta (#9). */
    List<RoletaSession> findByUserIdAndStatus(UUID userId, String status);

    /** "Recomeçar" da trilha desde um instante (limite diário de reinícios — antifarm). */
    long countByUserIdAndTrilhaIdAndCycleStartTrueAndStartedAtAfter(UUID userId, String trilhaId, java.time.Instant since);

    /** Exclusão de conta: remove as sessões do usuário (FK NO ACTION); respostas caem por CASCADE. */
    @Modifying
    @Query("delete from RoletaSession s where s.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);

    /**
     * Métricas de jogadas agrupadas por trilha_id (admin):
     * [trilhaId, totalSessions, distinctUsers, finishedSessions, avgAccuracyPercent].
     */
    @org.springframework.data.jpa.repository.Query(value = """
        SELECT rs.trilha_id,
               COUNT(*),
               COUNT(DISTINCT rs.user_id),
               SUM(CASE WHEN rs.status = 'FINISHED' THEN 1 ELSE 0 END),
               AVG(CASE WHEN rs.total_answered > 0
                        THEN rs.total_correct::float / rs.total_answered ELSE NULL END) * 100
        FROM roleta_sessions rs
        GROUP BY rs.trilha_id
        """, nativeQuery = true)
    List<Object[]> aggregateMetricsByTrilha();
}
