package com.platform.modules.ranking;

import com.platform.modules.ranking.entity.RankingEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RankingEntryRepository extends JpaRepository<RankingEntry, UUID> {

    Optional<RankingEntry> findByBoardAndCycleAndUserId(String board, String cycle, UUID userId);

    /** Todas as pontuações de um board/ciclo (usado pelo fechamento semanal das Ligas). */
    List<RankingEntry> findByBoardAndCycle(String board, String cycle);

    /** Pontuações de um board/ciclo para um conjunto de usuários (placar de uma divisão). */
    List<RankingEntry> findByBoardAndCycleAndUserIdIn(String board, String cycle, Collection<UUID> userIds);

    /** Top do board/ciclo: maior score primeiro; empate por menor tiebreak, depois por quem chegou antes. */
    List<RankingEntry> findByBoardAndCycleOrderByScoreDescTiebreakAscUpdatedAtAsc(
        String board, String cycle, Pageable pageable);

    /** Quantos têm score estritamente maior — base da posição do usuário (posição = essa contagem + 1). */
    long countByBoardAndCycleAndScoreGreaterThan(String board, String cycle, long score);
}
