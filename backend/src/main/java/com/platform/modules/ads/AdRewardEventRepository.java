package com.platform.modules.ads;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AdRewardEventRepository extends JpaRepository<AdRewardEvent, UUID> {

    long countByUserIdAndRewardTypeAndCreatedAtAfter(UUID userId, String rewardType, Instant after);

    /** Última recompensa de um tipo (intervalo entre vídeos de corações). */
    Optional<AdRewardEvent> findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(UUID userId, String rewardType);
}
