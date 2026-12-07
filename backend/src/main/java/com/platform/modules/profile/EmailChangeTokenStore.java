package com.platform.modules.profile;

import com.platform.shared.security.TokenHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Tokens de alteração de e-mail persistidos em PostgreSQL (tabela email_change_tokens).
 * O token plano é enviado ao usuário; apenas o hash SHA-256 é guardado. Uso único via used_at.
 */
@Component
@RequiredArgsConstructor
class EmailChangeTokenStore {

    record Entry(String currentEmail, String newEmail, Instant expiresAt) {}

    private final EmailChangeTokenRepository repository;

    @Transactional
    void save(String token, String currentEmail, String newEmail, Instant expiresAt) {
        repository.save(EmailChangeToken.builder()
            .tokenHash(TokenHasher.hash(token))
            .currentEmail(currentEmail)
            .newEmail(newEmail)
            .expiresAt(expiresAt)
            .build());
    }

    @Transactional(readOnly = true)
    Optional<Entry> findByToken(String token) {
        return repository.findByTokenHash(TokenHasher.hash(token))
            .filter(t -> t.getUsedAt() == null)
            .filter(t -> Instant.now().isBefore(t.getExpiresAt()))
            .map(t -> new Entry(t.getCurrentEmail(), t.getNewEmail(), t.getExpiresAt()));
    }

    @Transactional
    void consume(String token) {
        repository.findByTokenHash(TokenHasher.hash(token)).ifPresent(t -> {
            t.setUsedAt(Instant.now());
            repository.save(t);
        });
    }
}
