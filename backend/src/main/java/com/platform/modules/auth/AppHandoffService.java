package com.platform.modules.auth;

import com.platform.modules.auth.dto.AppHandoffDtos.AppHandoffResponse;
import com.platform.modules.auth.dto.LoginResponse;
import com.platform.shared.entity.Role;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.security.JwtService;
import com.platform.shared.security.TokenHasher;
import com.platform.shared.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

/**
 * Continuidade de login do site (no celular) para o app: o usuário logado no web pede um código
 * de uso único, o site abre o app com esse código no deep link e o app o troca pela sessão.
 * Nenhum token de sessão trafega na URL; o código vale {@link #TTL}, uma única vez, e só o hash
 * fica no banco.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppHandoffService {

    static final Duration TTL = Duration.ofMinutes(2);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID = "Código inválido ou expirado. Abra o app pelo site novamente.";

    private final AppHandoffCodeRepository repository;
    private final UserRepository userRepository;
    private final UserDetailsServiceImpl userDetailsService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PlanResolverService planResolverService;

    /** Gera um código para o usuário autenticado (e-mail = principal do JWT). */
    @Transactional
    public AppHandoffResponse create(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        Instant now = Instant.now();
        repository.deleteExpiredBefore(now);
        repository.save(AppHandoffCode.builder()
            .tokenHash(TokenHasher.hash(code))
            .userId(user.getId())
            .expiresAt(now.plus(TTL))
            .build());

        log.info("event=app_handoff_created userId={}", user.getId());
        return new AppHandoffResponse(code, TTL.toSeconds());
    }

    /** Troca o código pela sessão do usuário (mesma resposta do login). Uso único. */
    @Transactional
    public LoginResponse redeem(String code) {
        AppHandoffCode handoff = repository.findByTokenHash(TokenHasher.hash(code.trim()))
            .orElseThrow(() -> BusinessException.badRequest(INVALID));
        Instant now = Instant.now();
        if (handoff.getUsedAt() != null || !now.isBefore(handoff.getExpiresAt())) {
            log.warn("event=app_handoff_rejected userId={} used={}", handoff.getUserId(), handoff.getUsedAt() != null);
            throw BusinessException.badRequest(INVALID);
        }
        handoff.setUsedAt(now);
        repository.save(handoff);

        User user = userRepository.findById(handoff.getUserId())
            .orElseThrow(() -> BusinessException.badRequest(INVALID));
        // Mesmas travas do login: conta suspensa ou e-mail não confirmado não ganha sessão.
        if (!"ACTIVE".equals(user.getStatus()) || user.getEmailVerifiedAt() == null) {
            throw BusinessException.forbidden("Não foi possível entrar com esta conta. Faça login no app.");
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String accessToken = jwtService.generateAccessToken(userDetails);
        String refreshToken = refreshTokenService.issue(user, userDetails);
        List<String> roles = user.getRoles().stream().map(Role::getName).toList();

        log.info("event=app_handoff_redeemed userId={}", user.getId());
        return new LoginResponse(accessToken, refreshToken, "Bearer", 3600L,
            new LoginResponse.UserSummary(user.getId().toString(), user.getName(), user.getEmail(), roles,
                planResolverService.resolveActivePlanId(user.getId())));
    }
}
