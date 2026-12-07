package com.platform.modules.auth;

import com.platform.modules.auth.dto.GoogleAuthRequest;
import com.platform.modules.auth.dto.LoginResponse;
import com.platform.modules.auth.dto.SignupOrigin;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.Role;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.RoleRepository;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.security.JwtService;
import com.platform.shared.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    private final JwtDecoder googleJwtDecoder;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserProgressRepository userProgressRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final UserDetailsServiceImpl userDetailsService;
    private final EmailProvider emailProvider;
    private final PlanResolverService planResolverService;

    @Transactional
    public LoginResponse googleAuth(GoogleAuthRequest request) {
        Jwt googleToken;
        try {
            googleToken = googleJwtDecoder.decode(request.idToken());
        } catch (JwtException e) {
            log.warn("event=google_auth_invalid_token error={}", e.getMessage());
            throw BusinessException.badRequest("Token Google inválido ou expirado");
        }

        String email = googleToken.getClaimAsString("email");
        String name  = googleToken.getClaimAsString("name");
        Boolean emailVerified = googleToken.getClaimAsBoolean("email_verified");

        if (email == null || !Boolean.TRUE.equals(emailVerified)) {
            throw BusinessException.badRequest("E-mail Google não verificado");
        }

        User user = userRepository.findByEmail(email)
            .orElseGet(() -> createGoogleUser(email, name, request.origin()));

        // Conta suspensa não pode obter sessão nova pelo Google (espelha o bloqueio do login por senha).
        if (!"ACTIVE".equals(user.getStatus())) {
            log.warn("event=google_login_blocked_suspended email={}", email);
            throw BusinessException.forbidden("Conta suspensa. Entre em contato com o suporte.");
        }

        if (user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(Instant.now());
            userRepository.save(user);
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        String accessToken  = jwtService.generateAccessToken(userDetails);
        String refreshToken = refreshTokenService.issue(user, userDetails);
        List<String> roles  = user.getRoles().stream().map(Role::getName).toList();

        log.info("event=google_login email={}", email);

        return new LoginResponse(
            accessToken, refreshToken, "Bearer", 3600L,
            new LoginResponse.UserSummary(
                user.getId().toString(), user.getName(), user.getEmail(), roles,
                planResolverService.resolveActivePlanId(user.getId())
            )
        );
    }

    private User createGoogleUser(String email, String name, SignupOrigin origin) {
        Role studentRole = roleRepository.findByName("STUDENT")
            .orElseThrow(() -> new IllegalStateException("Role STUDENT não encontrada"));

        User newUser = User.builder()
            .name(name != null ? name : email)
            .email(email)
            .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
            .emailVerifiedAt(Instant.now())
            .build();
        newUser.getRoles().add(studentRole);
        SignupOriginPolicy.applyTo(newUser, origin);
        newUser = userRepository.save(newUser);

        userProgressRepository.save(UserProgress.builder().user(newUser).build());
        emailProvider.sendWelcome(email, newUser.getName());

        log.info("event=user_registered_google email={} source={}", email, newUser.getSignupSource());
        return newUser;
    }
}
