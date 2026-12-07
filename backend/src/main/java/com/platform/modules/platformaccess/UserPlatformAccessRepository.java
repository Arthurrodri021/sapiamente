package com.platform.modules.platformaccess;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserPlatformAccessRepository extends JpaRepository<UserPlatformAccess, UUID> {

    Optional<UserPlatformAccess> findByUserIdAndPlatform(UUID userId, ClientPlatform platform);

    /** Acessos de vários usuários de uma vez (listagem admin, sem N+1). */
    List<UserPlatformAccess> findByUserIdIn(Collection<UUID> userIds);
}
