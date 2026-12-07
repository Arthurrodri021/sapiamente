package com.platform.modules.auth;

import com.platform.modules.auth.dto.*;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.Role;
import com.platform.shared.entity.User;
import com.platform.shared.legal.TermsPolicy;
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
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsServiceImpl userDetailsService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final EmailProvider emailProvider;
    private final PasswordResetTokenStore passwordResetTokenStore;
    private final EmailConfirmationStore emailConfirmationStore;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserProgressRepository userProgressRepository;
    private final PlanResolverService planResolverService;

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw BusinessException.conflict("E-mail já cadastrado");
        }

        Role studentRole = roleRepository.findByName("STUDENT")
            .orElseThrow(() -> new IllegalStateException("Role STUDENT não encontrada"));

        User user = User.builder()
            .name(request.name())
            .email(request.email())
            .passwordHash(passwordEncoder.encode(request.password()))
            .birthDate(request.birthDate())
            // Aceite dos Termos coletado no cadastro (checkbox obrigatório) — grava versão vigente.
            .termsAcceptedAt(Instant.now())
            .termsVersion(TermsPolicy.CURRENT_VERSION)
            .build();
        user.getRoles().add(studentRole);
        SignupOriginPolicy.applyTo(user, request.origin());
        user = userRepository.save(user);

        UserProgress progress = UserProgress.builder()
            .user(user)
            .build();
        userProgressRepository.save(progress);

        String confirmationToken = UUID.randomUUID().toString();
        emailConfirmationStore.save(confirmationToken, request.email(), Instant.now().plus(24, ChronoUnit.HOURS));
        emailProvider.sendEmailConfirmation(request.email(), confirmationToken);
        // Boas-vindas só após a confirmação do e-mail (ver confirmEmail).

        log.info("event=user_registered email={} source={}", request.email(), user.getSignupSource());
        return new RegisterResponse(user.getId().toString(), user.getName(), user.getEmail());
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String ip = com.platform.shared.security.ClientIp.fromCurrentRequest();
        try {
            authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
            );
        } catch (org.springframework.security.core.AuthenticationException ex) {
            // Auditoria de credencial inválida (complementa o rate limiting na detecção de brute force).
            log.warn("event=login_failed email={} ip={}", request.email(), ip);
            throw ex;
        }

        User user = userRepository.findByEmail(request.email())
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        if (user.getEmailVerifiedAt() == null) {
            log.warn("event=login_blocked_unverified email={} ip={}", request.email(), ip);
            throw BusinessException.forbidden("Confirme seu e-mail antes de fazer login. Verifique sua caixa de entrada.");
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            log.warn("event=login_blocked_suspended email={} ip={}", request.email(), ip);
            throw BusinessException.forbidden("Conta suspensa. Entre em contato com o suporte.");
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(request.email());
        String accessToken = jwtService.generateAccessToken(userDetails);
        String refreshToken = refreshTokenService.issue(user, userDetails);

        List<String> roles = user.getRoles().stream().map(Role::getName).toList();
        String planId = resolveActivePlanId(user);

        log.info("event=user_login email={} ip={}", request.email(), ip);

        return new LoginResponse(
            accessToken,
            refreshToken,
            "Bearer",
            3600L,
            new LoginResponse.UserSummary(
                user.getId().toString(),
                user.getName(),
                user.getEmail(),
                roles,
                planId
            )
        );
    }

    @Transactional
    public LoginResponse refresh(RefreshTokenRequest request) {
        final String email;
        final UserDetails userDetails;
        try {
            email = jwtService.extractUsername(request.refreshToken());
            userDetails = userDetailsService.loadUserByUsername(email);
            if (!jwtService.isTokenValid(request.refreshToken(), userDetails)) {
                throw BusinessException.forbidden();
            }
            // Access token apresentado como refresh: recusa. Refresh legado (sem typ) segue aceito —
            // a validação real é o hash na tabela refresh_tokens (rotate) — para não deslogar todos.
            if (JwtService.TYPE_ACCESS.equals(jwtService.extractTokenType(request.refreshToken()))) {
                throw BusinessException.forbidden();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw BusinessException.forbidden();
        }

        User user = userRepository.findByEmail(email)
            .orElseThrow(BusinessException::forbidden);

        if (!"ACTIVE".equals(user.getStatus())) {
            log.warn("event=refresh_blocked_suspended email={}", email);
            throw BusinessException.forbidden();
        }

        // Rotaciona: valida no banco, revoga o antigo e emite um novo (detecta reuso).
        String newRefreshToken = refreshTokenService.rotate(request.refreshToken(), user, userDetails);

        List<String> roles = user.getRoles().stream().map(Role::getName).toList();
        String planId = resolveActivePlanId(user);

        return new LoginResponse(
            jwtService.generateAccessToken(userDetails),
            newRefreshToken,
            "Bearer",
            3600L,
            new LoginResponse.UserSummary(user.getId().toString(), user.getName(), email, roles, planId)
        );
    }

    /** Logout: revoga o refresh token apresentado. */
    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revoke(request.refreshToken());
        log.info("event=logout");
    }

    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        String message = "Se esse e-mail estiver cadastrado, você receberá as instruções em breve.";

        if (!userRepository.existsByEmail(request.email())) {
            log.info("event=forgot_password_email_not_found email_hash={}", request.email().hashCode());
            return new ForgotPasswordResponse(message);
        }

        String token = UUID.randomUUID().toString();
        passwordResetTokenStore.save(token, request.email(), Instant.now().plus(1, ChronoUnit.HOURS));
        emailProvider.sendPasswordReset(request.email(), token);

        log.info("event=forgot_password_sent email={}", request.email());
        return new ForgotPasswordResponse(message);
    }

    @Transactional
    public ForgotPasswordResponse resetPassword(ResetPasswordRequest request) {
        String email = passwordResetTokenStore.findEmailByToken(request.token())
            .orElseThrow(() -> BusinessException.badRequest("Token inválido ou expirado"));

        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.badRequest("Usuário não encontrado"));

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        passwordResetTokenStore.invalidate(request.token());

        // Sessões existentes não podem sobreviver a um reset de senha (ex.: sessão de um atacante).
        refreshTokenService.revokeAllForUser(user);
        log.info("event=refresh_tokens_revoked_on_password_reset email={}", email);

        emailProvider.sendPasswordChanged(email);

        log.info("event=password_reset email={}", email);
        return new ForgotPasswordResponse("Senha redefinida com sucesso.");
    }

    @Transactional
    public LoginResponse confirmEmail(String token) {
        String email = emailConfirmationStore.findEmailByToken(token)
            .orElseThrow(() -> BusinessException.badRequest("Token de confirmação inválido ou expirado"));

        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.badRequest("Usuário não encontrado"));

        user.setEmailVerifiedAt(Instant.now());
        userRepository.save(user);
        emailConfirmationStore.confirm(token);

        // Boas-vindas só agora, depois que o usuário confirmou o e-mail (token de uso único => 1x).
        emailProvider.sendWelcome(email, user.getName());

        log.info("event=email_confirmed email={}", email);

        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        String accessToken = jwtService.generateAccessToken(userDetails);
        String refreshToken = refreshTokenService.issue(user, userDetails);

        List<String> roles = user.getRoles().stream().map(Role::getName).toList();
        String planId = resolveActivePlanId(user);

        return new LoginResponse(
            accessToken,
            refreshToken,
            "Bearer",
            3600L,
            new LoginResponse.UserSummary(
                user.getId().toString(),
                user.getName(),
                user.getEmail(),
                roles,
                planId
            )
        );
    }

    public ForgotPasswordResponse resendConfirmation(ResendConfirmationRequest request) {
        String message = "Se esse e-mail estiver cadastrado, você receberá um novo link em breve.";

        if (!userRepository.existsByEmail(request.email())) {
            return new ForgotPasswordResponse(message);
        }

        String token = UUID.randomUUID().toString();
        emailConfirmationStore.save(token, request.email(), Instant.now().plus(24, ChronoUnit.HOURS));
        emailProvider.sendEmailConfirmation(request.email(), token);

        log.info("event=confirmation_resent email={}", request.email());
        return new ForgotPasswordResponse(message);
    }

    private String resolveActivePlanId(User user) {
        return planResolverService.resolveActivePlanId(user.getId());
    }
}
