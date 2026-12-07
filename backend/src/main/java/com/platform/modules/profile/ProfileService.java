package com.platform.modules.profile;

import com.platform.modules.auth.RefreshTokenService;
import com.platform.modules.profile.dto.ChangePasswordRequest;
import com.platform.modules.profile.dto.ChangePasswordResponse;
import com.platform.modules.profile.dto.EmailChangeConfirmRequest;
import com.platform.modules.profile.dto.EmailChangeRequest;
import com.platform.modules.profile.dto.EmailChangeResponse;
import com.platform.modules.profile.dto.UpdateProfileRequest;
import com.platform.modules.profile.dto.UserProfileResponse;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.Role;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.legal.TermsPolicy;
import com.platform.config.RoletaConfig;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.security.JwtService;
import com.platform.shared.service.XpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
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
public class ProfileService {

    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailProvider emailProvider;
    private final EmailChangeTokenStore emailChangeTokenStore;
    private final XpService xpService;
    private final PlanResolverService planResolverService;
    private final RoletaConfig roletaConfig;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    @Transactional
    public UserProfileResponse getProfile(String email) {
        log.info("event=get_profile email={}", email);
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        // Recompensa diária virou coleta explícita (PD-4): o aluno coleta via POST /api/rewards/claim
        // (calendário/modal), não mais automaticamente ao abrir o perfil.
        return toResponse(user, progress);
    }

    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        log.info("event=update_profile email={} name={}", email, request.name());
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        user.setName(request.name());
        User saved = userRepository.save(user);

        UserProgress progress = userProgressRepository.findByUserId(saved.getId())
            .orElseGet(() -> UserProgress.builder().user(saved).build());

        return toResponse(saved, progress);
    }

    @Transactional
    public ChangePasswordResponse changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw BusinessException.badRequest("Senha atual incorreta");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw BusinessException.badRequest("A nova senha não pode ser igual à senha atual");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        // Encerra todas as sessões (quem roubou um refresh perde o acesso) e reabre só a atual.
        refreshTokenService.revokeAllForUser(user);
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        String refreshToken = refreshTokenService.issue(user, userDetails);
        String accessToken = jwtService.generateAccessToken(userDetails);

        emailProvider.sendPasswordChanged(email);
        log.info("event=password_changed email={} sessions_revoked=true", email);
        return new ChangePasswordResponse("Senha alterada com sucesso.", accessToken, refreshToken);
    }

    @Transactional
    public EmailChangeResponse requestEmailChange(String currentEmail, EmailChangeRequest request) {
        User user = userRepository.findByEmail(currentEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw BusinessException.badRequest("Senha atual incorreta");
        }

        if (currentEmail.equalsIgnoreCase(request.newEmail())) {
            throw BusinessException.badRequest("O novo e-mail deve ser diferente do e-mail atual");
        }

        // Anti-enumeração: se o novo e-mail já existe, retorna sucesso sem enviar e-mail
        if (userRepository.findByEmail(request.newEmail()).isPresent()) {
            log.warn("event=email_change_skipped_existing new_email={}", request.newEmail());
            return new EmailChangeResponse("Se o endereço for válido, um link de verificação foi enviado.");
        }

        String token = UUID.randomUUID().toString();
        emailChangeTokenStore.save(token, currentEmail, request.newEmail(), Instant.now().plus(24, ChronoUnit.HOURS));
        emailProvider.sendEmailChangeVerification(request.newEmail(), token);
        log.info("event=email_change_requested current_email={}", currentEmail);

        return new EmailChangeResponse("Se o endereço for válido, um link de verificação foi enviado.");
    }

    @Transactional
    public EmailChangeResponse confirmEmailChange(EmailChangeConfirmRequest request) {
        EmailChangeTokenStore.Entry entry = emailChangeTokenStore.findByToken(request.token())
            .orElseThrow(() -> BusinessException.badRequest("Link inválido ou expirado"));

        User user = userRepository.findByEmail(entry.currentEmail())
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        // Revalida disponibilidade: o e-mail pode ter sido cadastrado por outra conta entre a
        // solicitação e a confirmação. O token é consumido mesmo no conflito para impedir reuso
        // do link — o usuário deve iniciar uma nova solicitação de troca.
        if (userRepository.existsByEmail(entry.newEmail())) {
            emailChangeTokenStore.consume(request.token());
            log.warn("event=email_change_conflict new_email={}", entry.newEmail());
            throw BusinessException.conflict("E-mail já está em uso");
        }

        String oldEmail = user.getEmail();
        user.setEmail(entry.newEmail());
        userRepository.save(user);

        emailChangeTokenStore.consume(request.token());
        emailProvider.sendEmailChangeNotification(oldEmail, entry.newEmail());
        log.info("event=email_change_confirmed old_email={} new_email={}", oldEmail, entry.newEmail());

        return new EmailChangeResponse("E-mail alterado com sucesso. Faça login com o novo endereço.");
    }

    private UserProfileResponse toResponse(User user, UserProgress progress) {
        List<String> roles = user.getRoles().stream().map(Role::getName).toList();
        return new UserProfileResponse(
            user.getId().toString(),
            user.getName(),
            user.getEmail(),
            roles,
            planResolverService.resolveActivePlanId(user.getId()),
            progress.getLevel(),
            progress.getXp(),
            XpService.effectiveStreak(progress, xpService.today()),
            user.getEmailVerifiedAt() != null,
            progress.getCoins(),
            progress.getLives(),
            roletaConfig.getMaxLives(),
            XpService.xpToNextLevel(progress.getXp(), progress.getLevel()),
            XpService.levelThreshold(progress.getXp(), progress.getLevel()),
            userAvatarRepository.existsById(user.getId()),
            TermsPolicy.isAccepted(user.getTermsVersion())
        );
    }

    /** Registra o aceite dos Termos de Uso na versão vigente. */
    @Transactional
    public UserProfileResponse acceptTerms(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
        user.setTermsAcceptedAt(Instant.now());
        user.setTermsVersion(TermsPolicy.CURRENT_VERSION);
        User saved = userRepository.save(user);
        log.info("event=terms_accepted email={} version={}", email, TermsPolicy.CURRENT_VERSION);
        UserProgress progress = userProgressRepository.findByUserId(saved.getId())
            .orElseGet(() -> UserProgress.builder().user(saved).build());
        return toResponse(saved, progress);
    }
}
