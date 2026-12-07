package com.platform.modules.platformaccess;

import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registra de qual plataforma (app, web no celular, web no computador) o usuário acessa.
 * Chamado a cada requisição autenticada, mas só escreve no banco no máximo uma vez a cada
 * {@link #THROTTLE} por (usuário, plataforma) — o resto é descartado em memória.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformAccessService {

    static final Duration THROTTLE = Duration.ofMinutes(15);
    private static final int MAX_CACHE = 50_000;

    private final UserPlatformAccessRepository repository;
    private final UserRepository userRepository;

    private final Map<String, Instant> lastWrite = new ConcurrentHashMap<>();

    /** Nunca lança: falha ao registrar não pode derrubar a requisição do usuário. */
    public void record(String email, ClientPlatform platform) {
        if (email == null || platform == null) return;
        Instant now = Instant.now();
        String key = email + '|' + platform;
        Instant prev = lastWrite.get(key);
        if (prev != null && prev.plus(THROTTLE).isAfter(now)) return;
        if (lastWrite.size() > MAX_CACHE) lastWrite.clear();
        lastWrite.put(key, now);

        try {
            userRepository.findByEmail(email).ifPresent(user -> {
                UserPlatformAccess access = repository.findByUserIdAndPlatform(user.getId(), platform)
                    .orElseGet(() -> UserPlatformAccess.builder()
                        .userId(user.getId()).platform(platform).firstSeenAt(now).build());
                access.setLastSeenAt(now);
                repository.save(access);
            });
        } catch (Exception e) {
            log.warn("event=platform_access_record_failed platform={} error={}", platform, e.getMessage());
        }
    }
}
