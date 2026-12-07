package com.platform.modules.powerup.repository;

import com.platform.modules.powerup.entity.PowerUpGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PowerUpGrantRepository extends JpaRepository<PowerUpGrant, UUID> {
}
