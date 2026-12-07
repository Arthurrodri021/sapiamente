package com.platform.modules.push;

import com.platform.modules.push.entity.PushToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushTokenRepository extends JpaRepository<PushToken, UUID> {

    /** Um token pertence a um único dispositivo — chave do upsert. */
    Optional<PushToken> findByToken(String token);

    /** Todos os tokens ativos de um usuário (para enviar push). */
    List<PushToken> findByUserId(UUID userId);
}
