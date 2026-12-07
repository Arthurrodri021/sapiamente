package com.platform.modules.powerup.repository;

import com.platform.modules.powerup.entity.UserTrilhaLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserTrilhaLevelRepository extends JpaRepository<UserTrilhaLevel, UserTrilhaLevel.Id> {

    Optional<UserTrilhaLevel> findByUserIdAndTrilhaKey(UUID userId, String trilhaKey);
}
