package com.platform.modules.survival;

import com.platform.modules.survival.entity.SurvivalRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SurvivalRunRepository extends JpaRepository<SurvivalRun, UUID> {

    /** Rodada em andamento do usuário (para retomar). */
    Optional<SurvivalRun> findFirstByUserIdAndStatusOrderByStartedAtDesc(UUID userId, String status);
}
