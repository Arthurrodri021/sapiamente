package com.platform.shared.repository;

import com.platform.shared.entity.UserAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserAchievementRepository extends JpaRepository<UserAchievement, UserAchievement.Id> {

    @Query("SELECT ua.id.achievementId FROM UserAchievement ua WHERE ua.id.userId = :userId")
    Set<Integer> findAchievementIdsByUserId(@Param("userId") UUID userId);

    /** Conquistas do usuário com a data de desbloqueio (para o painel de hover). */
    List<UserAchievement> findByIdUserId(UUID userId);
}
