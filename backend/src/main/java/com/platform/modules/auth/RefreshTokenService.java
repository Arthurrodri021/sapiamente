package com.platform.modules.auth;

import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.security.JwtService;
import com.platform.shared.security.TokenHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Emite, rotaciona e revoga refresh tokens persistidos.
 * Cada login inicia uma "família"; a rotação mantém a família e revoga o token anterior.
 * O reuso de um token já revogado invalida toda a família (token theft detection).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final JwtService jwtService;

    /** Emite um refresh token novo numa nova família (usado em login/cadastro/google). */
    @Transactional
    public String issue(User user, UserDetails userDetails) {
        return persist(user, userDetails, UUID.randomUUID());
    }

    /** Valida o refresh apresentado, revoga-o e emite um novo na mesma família. */
    @Transactional
    public String rotate(String oldToken, User user, UserDetails userDetails) {
        RefreshToken stored = repository.findByTokenHash(TokenHasher.hash(oldToken))
            .orElseThrow(BusinessException::forbidden);

        if (stored.getRevokedAt() != null) {
            // Token já rotacionado sendo reapresentado → possível roubo. Revoga a família inteira.
            repository.revokeFamily(stored.getFamilyId(), Instant.now());
            log.warn("event=refresh_reuse_detected familyId={}", stored.getFamilyId());
            throw BusinessException.forbidden();
        }
        if (Instant.now().isAfter(stored.getExpiresAt())) {
            throw BusinessException.forbidden();
        }

        stored.setRevokedAt(Instant.now());
        repository.save(stored);
        return persist(user, userDetails, stored.getFamilyId());
    }

    /** Revoga TODOS os refresh tokens ativos do usuário (ex.: após reset de senha). */
    @Transactional
    public void revokeAllForUser(User user) {
        repository.revokeAllByUserId(user.getId(), Instant.now());
    }

    /** Revoga o refresh apresentado (logout). Silencioso se o token não existir. */
    @Transactional
    public void revoke(String token) {
        repository.findByTokenHash(TokenHasher.hash(token)).ifPresent(t -> {
            if (t.getRevokedAt() == null) {
                t.setRevokedAt(Instant.now());
                repository.save(t);
            }
        });
    }

    private String persist(User user, UserDetails userDetails, UUID familyId) {
        String token = jwtService.generateRefreshToken(userDetails);
        repository.save(RefreshToken.builder()
            .user(user)
            .tokenHash(TokenHasher.hash(token))
            .familyId(familyId)
            .expiresAt(Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs()))
            .build());
        return token;
    }
}
