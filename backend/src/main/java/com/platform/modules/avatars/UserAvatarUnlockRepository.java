package com.platform.modules.avatars;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserAvatarUnlockRepository extends JpaRepository<UserAvatarUnlock, UUID> {

    List<UserAvatarUnlock> findByUserId(UUID userId);

    boolean existsByUserIdAndAvatarId(UUID userId, String avatarId);
}
