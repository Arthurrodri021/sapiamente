package com.platform.modules.push;

import com.platform.modules.push.dto.RegisterPushTokenRequest;
import com.platform.modules.push.entity.PushToken;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Registro dos tokens de push (FCM/APNs) dos dispositivos do usuário (app mobile).
 * O envio real de notificações é uma etapa futura — aqui só persistimos/atualizamos os tokens.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushTokenService {

    private static final Set<String> PLATFORMS = Set.of("ANDROID", "IOS", "WEB");

    private final PushTokenRepository pushTokenRepository;
    private final UserRepository userRepository;

    /**
     * Upsert por token: se o token já existe (mesmo dispositivo), atualiza o dono/plataforma e
     * o {@code lastSeenAt}; senão cria. Isso trata o caso de o aparelho relogar com outra conta
     * (o token migra para o novo usuário) e evita duplicatas.
     */
    @Transactional
    public void register(String userEmail, RegisterPushTokenRequest request) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        String platform = normalizePlatform(request.platform());
        String token = request.token().trim();
        UUID userId = user.getId();

        PushToken entity = pushTokenRepository.findByToken(token)
            .orElseGet(() -> PushToken.builder().token(token).build());

        entity.setUserId(userId);
        entity.setPlatform(platform);
        entity.setDeviceId(request.deviceId());
        entity.setLastSeenAt(Instant.now());

        pushTokenRepository.save(entity);
        log.debug("event=push_token_registered user_id={} platform={}", userId, platform);
    }

    /** Normaliza para ANDROID|IOS|WEB; valor desconhecido cai em ANDROID (app inicial). */
    private String normalizePlatform(String raw) {
        String p = raw == null ? "" : raw.trim().toUpperCase();
        return PLATFORMS.contains(p) ? p : "ANDROID";
    }
}
