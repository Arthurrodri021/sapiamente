package com.platform.shared.repository;

import com.platform.shared.entity.UserProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProgressRepository extends JpaRepository<UserProgress, UUID> {
    Optional<UserProgress> findByUserId(UUID userId);

    /** Usuários cuja janela de recarga de corações já venceu (para o job de reabastecimento). */
    List<UserProgress> findByHeartsResetAtIsNotNullAndHeartsResetAtLessThanEqual(Instant now);
}
