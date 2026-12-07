package com.platform.modules.powerup.repository;

import com.platform.modules.powerup.entity.PowerUp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PowerUpRepository extends JpaRepository<PowerUp, String> {

    List<PowerUp> findByActiveTrueOrderByPositionAsc();
}
