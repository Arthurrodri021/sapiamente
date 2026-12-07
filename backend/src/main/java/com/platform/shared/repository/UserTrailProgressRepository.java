package com.platform.shared.repository;

import com.platform.shared.entity.UserTrailProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface UserTrailProgressRepository extends JpaRepository<UserTrailProgress, UserTrailProgress.Id> {

    List<UserTrailProgress> findByIdUserId(UUID userId);
}
