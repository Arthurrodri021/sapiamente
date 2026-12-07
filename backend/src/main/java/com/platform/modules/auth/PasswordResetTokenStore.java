package com.platform.modules.auth;

import com.platform.shared.security.TokenHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Tokens de recuperação de senha persistidos em PostgreSQL (tabela password_reset_tokens).
 * O token plano é enviado ao usuário; apenas o hash SHA-256 é guardado. Uso único via used_at.
 */
@Component
@RequiredArgsConstructor
class PasswordResetTokenStore {

    private final PasswordResetTokenRepository repository;

    @Transactional
    void save(String token, String email, Instant expiresAt) {
        repository.save(PasswordResetToken.builder()
            .tokenHash(TokenHasher.hash(token))
            .email(email)
            .expiresAt(expiresAt)
            .build());
    }

    @Transactional(readOnly = true)
    Optional<String> findEmailByToken(String token) {
        return repository.findByTokenHash(TokenHasher.hash(token))
            .filter(t -> t.getUsedAt() == null)
            .filter(t -> Instant.now().isBefore(t.getExpiresAt()))
            .map(PasswordResetToken::getEmail);
    }

    @Transactional
    void invalidate(String token) {
        repository.findByTokenHash(TokenHasher.hash(token)).ifPresent(t -> {
            t.setUsedAt(Instant.now());
            repository.save(t);
        });
    }
}
