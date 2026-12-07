package com.platform.modules.powerup.repository;

import com.platform.modules.powerup.entity.UserPowerUp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserPowerUpRepository extends JpaRepository<UserPowerUp, UserPowerUp.Id> {

    List<UserPowerUp> findByUserId(UUID userId);

    Optional<UserPowerUp> findByUserIdAndPowerUpCode(UUID userId, String powerUpCode);
}
