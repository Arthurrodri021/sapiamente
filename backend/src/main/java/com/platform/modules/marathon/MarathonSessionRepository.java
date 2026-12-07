package com.platform.modules.marathon;

import com.platform.modules.marathon.entity.MarathonSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MarathonSessionRepository extends JpaRepository<MarathonSession, UUID> {

    /** Sessão em andamento do usuário (para retomar / encerrar). */
    Optional<MarathonSession> findFirstByUserIdAndStatusOrderByStartedAtDesc(UUID userId, String status);
}
