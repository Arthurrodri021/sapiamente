package com.platform.shared.repository;

import com.platform.shared.entity.Achievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AchievementRepository extends JpaRepository<Achievement, Integer> {
    List<Achievement> findByActiveTrueOrderByIdAsc();
    Optional<Achievement> findByCode(String code);
}
