package com.platform.modules.profile;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserAvatarRepository extends JpaRepository<UserAvatar, UUID> {

    /** Ids (dentre os passados) que têm avatar — sem carregar os bytes. Para o placar/cartão. */
    @Query("SELECT a.userId FROM UserAvatar a WHERE a.userId IN :ids")
    Set<UUID> findExistingIds(@Param("ids") Collection<UUID> ids);
}
