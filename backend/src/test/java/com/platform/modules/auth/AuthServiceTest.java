package com.platform.modules.auth;

import com.platform.modules.auth.dto.*;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock AuthenticationManager authenticationManager;
    @Mock UserDetailsServiceImpl userDetailsService;
    @Mock JwtService jwtService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EmailProvider emailProvider;
    @Mock PasswordResetTokenStore passwordResetTokenStore;
    @Mock EmailConfirmationStore emailConfirmationStore;
    @Mock RefreshTokenService refreshTokenService;
    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock PlanResolverService planResolverService;
    @Mock UserDetails userDetails;
    @InjectMocks AuthService authService;

    private final UUID userId = UUID.randomUUID();

    private User verifiedUser(String email) {
        User user = User.builder()
            .id(userId)
            .name("Ana")
            .email(email)
            .passwordHash("hash")
            .emailVerifiedAt(Instant.now())
            .build();
        user.getRoles().add(new Role(1, "STUDENT"));
        return user;
    }

    // ---------- register ----------

    @Test
    void register_duplicateEmail_isConflict_andDoesNotPersistAnything() {
        when(userRepository.existsByEmail("ana@x.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Ana", "ana@x.com", "Senha-forte1", null, true)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(emailProvider);
    }

    @Test
    void register_success_persistsUserProgressAndSendsConfirmation() {
        when(userRepository.existsByEmail("ana@x.com")).thenReturn(false);
        when(roleRepository.findByName("STUDENT")).thenReturn(Optional.of(new Role(1, "STUDENT")));
        when(passwordEncoder.encode("Senha-forte1")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });

        RegisterResponse response = authService.register(
            new RegisterRequest("Ana", "ana@x.com", "Senha-forte1", null, true));

        assertThat(response.userId()).isEqualTo(userId.toString());
        assertThat(response.name()).isEqualTo("Ana");
        assertThat(response.email()).isEqualTo("ana@x.com");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPasswordHash()).isEqualTo("encoded");
        assertThat(userCaptor.getValue().getRoles()).extracting(Role::getName).containsExactly("STUDENT");
        assertThat(userCaptor.getValue().getEmailVerifiedAt()).isNull(); // exige confirmação
        // Aceite dos Termos coletado no cadastro grava a versão vigente.
        assertThat(userCaptor.getValue().getTermsVersion())
            .isEqualTo(com.platform.shared.legal.TermsPolicy.CURRENT_VERSION);
        assertThat(userCaptor.getValue().getTermsAcceptedAt()).isNotNull();

        verify(userProgressRepository).save(any(UserProgress.class));
        verify(emailConfirmationStore).save(anyString(), eq("ana@x.com"), any(Instant.class));
        verify(emailProvider).sendEmailConfirmation(eq("ana@x.com"), anyString());
        // Boas-vindas NÃO sai no cadastro — só após a confirmação do e-mail.
        verify(emailProvider, never()).sendWelcome(anyString(), anyString());
        // Sem origem informada = cadastro direto.
        assertThat(userCaptor.getValue().getSignupSource()).isNull();
    }

    @Test
    void register_withOrigin_storesCleanedSignupOrigin() {
        when(userRepository.existsByEmail("ana@x.com")).thenReturn(false);
        when(roleRepository.findByName("STUDENT")).thenReturn(Optional.of(new Role(1, "STUDENT")));
        when(passwordEncoder.encode("Senha-forte1")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });

        authService.register(new RegisterRequest("Ana", "ana@x.com", "Senha-forte1", null, true,
            new com.platform.modules.auth.dto.SignupOrigin(
                " TikTok ", "Social", "enem-30s", "https://www.google.com/search?q=simulado+enem")));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertThat(saved.getSignupSource()).isEqualTo("tiktok");
        assertThat(saved.getSignupMedium()).isEqualTo("social");
        assertThat(saved.getSignupCampaign()).isEqualTo("enem-30s");
        // Só o domínio: caminho/busca podem conter dados pessoais.
        assertThat(saved.getSignupReferrer()).isEqualTo("google.com");
    }

    // ---------- login ----------

    @Test
    void login_unverifiedEmail_isForbidden_andIssuesNoTokens() {
        User user = verifiedUser("ana@x.com");
        user.setEmailVerifiedAt(null);
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("ana@x.com", "senha")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(jwtService, never()).generateAccessToken(any());
        verify(refreshTokenService, never()).issue(any(), any());
    }

    @Test
    void login_success_returnsTokensRolesAndResolvedPlan() {
        User user = verifiedUser("ana@x.com");
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(userDetails);
        when(jwtService.generateAccessToken(userDetails)).thenReturn("access-jwt");
        when(refreshTokenService.issue(user, userDetails)).thenReturn("refresh-jwt");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("premium-monthly");

        LoginResponse response = authService.login(new LoginRequest("ana@x.com", "senha"));

        verify(authenticationManager).authenticate(any());
        assertThat(response.accessToken()).isEqualTo("access-jwt");
        assertThat(response.refreshToken()).isEqualTo("refresh-jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().id()).isEqualTo(userId.toString());
        assertThat(response.user().roles()).containsExactly("STUDENT");
        assertThat(response.user().plan()).isEqualTo("premium-monthly");
    }

    // ---------- forgot password ----------

    @Test
    void forgotPassword_unknownEmail_returnsGenericMessageWithoutSendingEmail() {
        when(userRepository.existsByEmail("ghost@x.com")).thenReturn(false);

        ForgotPasswordResponse response =
            authService.forgotPassword(new ForgotPasswordRequest("ghost@x.com"));

        assertThat(response.message()).contains("Se esse e-mail estiver cadastrado");
        verify(passwordResetTokenStore, never()).save(anyString(), anyString(), any());
        verifyNoInteractions(emailProvider);
    }

    @Test
    void forgotPassword_knownEmail_savesTokenAndSendsEmail_withSameGenericMessage() {
        when(userRepository.existsByEmail("ana@x.com")).thenReturn(true);

        ForgotPasswordResponse known =
            authService.forgotPassword(new ForgotPasswordRequest("ana@x.com"));

        verify(passwordResetTokenStore).save(anyString(), eq("ana@x.com"), any(Instant.class));
        verify(emailProvider).sendPasswordReset(eq("ana@x.com"), anyString());

        // Anti-enumeração: mesma mensagem do caso "não cadastrado"
        when(userRepository.existsByEmail("ghost@x.com")).thenReturn(false);
        ForgotPasswordResponse unknown =
            authService.forgotPassword(new ForgotPasswordRequest("ghost@x.com"));
        assertThat(known.message()).isEqualTo(unknown.message());
    }

    // ---------- reset password ----------

    @Test
    void resetPassword_invalidOrExpiredToken_isBadRequest() {
        when(passwordResetTokenStore.findEmailByToken("bad-token")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordRequest("bad-token", "Nova-senha1")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userRepository, never()).save(any());
        verify(refreshTokenService, never()).revokeAllForUser(any());
    }

    @Test
    void resetPassword_validToken_updatesHashInvalidatesTokenAndNotifies() {
        User user = verifiedUser("ana@x.com");
        when(passwordResetTokenStore.findEmailByToken("good-token")).thenReturn(Optional.of("ana@x.com"));
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("Nova-senha1")).thenReturn("new-hash");

        ForgotPasswordResponse response = authService.resetPassword(
            new ResetPasswordRequest("good-token", "Nova-senha1"));

        assertThat(response.message()).isEqualTo("Senha redefinida com sucesso.");
        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(userRepository).save(user);
        verify(passwordResetTokenStore).invalidate("good-token");
        verify(emailProvider).sendPasswordChanged("ana@x.com");
    }

    @Test
    void resetPassword_validToken_revokesAllRefreshTokensOfTheUser() {
        User user = verifiedUser("ana@x.com");
        when(passwordResetTokenStore.findEmailByToken("good-token")).thenReturn(Optional.of("ana@x.com"));
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("Nova-senha1")).thenReturn("new-hash");

        authService.resetPassword(new ResetPasswordRequest("good-token", "Nova-senha1"));

        // Sessões antigas (inclusive de um eventual atacante) morrem junto com a senha antiga
        verify(refreshTokenService).revokeAllForUser(user);
    }

    // ---------- confirm e-mail ----------

    @Test
    void confirmEmail_invalidToken_isBadRequest() {
        when(emailConfirmationStore.findEmailByToken("bad")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.confirmEmail("bad"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void confirmEmail_validToken_marksVerifiedConsumesTokenAndLogsUserIn() {
        User user = verifiedUser("ana@x.com");
        user.setEmailVerifiedAt(null);
        when(emailConfirmationStore.findEmailByToken("tok")).thenReturn(Optional.of("ana@x.com"));
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(userDetails);
        when(jwtService.generateAccessToken(userDetails)).thenReturn("access-jwt");
        when(refreshTokenService.issue(user, userDetails)).thenReturn("refresh-jwt");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");

        LoginResponse response = authService.confirmEmail("tok");

        assertThat(user.getEmailVerifiedAt()).isNotNull();
        assertThat(response.accessToken()).isEqualTo("access-jwt");
        assertThat(response.user().plan()).isEqualTo("free");
        verify(emailConfirmationStore).confirm("tok");
        verify(userRepository).save(user);
        // Boas-vindas disparado só agora, na confirmação.
        verify(emailProvider).sendWelcome("ana@x.com", "Ana");
    }

    // ---------- resend confirmation ----------

    @Test
    void resendConfirmation_unknownEmail_returnsGenericMessageWithoutSending() {
        when(userRepository.existsByEmail("ghost@x.com")).thenReturn(false);

        ForgotPasswordResponse response =
            authService.resendConfirmation(new ResendConfirmationRequest("ghost@x.com"));

        assertThat(response.message()).contains("Se esse e-mail estiver cadastrado");
        verify(emailConfirmationStore, never()).save(anyString(), anyString(), any());
        verifyNoInteractions(emailProvider);
    }

    @Test
    void resendConfirmation_knownEmail_savesNewTokenAndSends() {
        when(userRepository.existsByEmail("ana@x.com")).thenReturn(true);

        ForgotPasswordResponse response =
            authService.resendConfirmation(new ResendConfirmationRequest("ana@x.com"));

        assertThat(response.message()).isNotBlank();
        verify(emailConfirmationStore).save(anyString(), eq("ana@x.com"), any(Instant.class));
        verify(emailProvider).sendEmailConfirmation(eq("ana@x.com"), anyString());
    }

    // ---------- logout ----------

    @Test
    void logout_revokesPresentedRefreshToken() {
        authService.logout(new RefreshTokenRequest("refresh-jwt"));

        verify(refreshTokenService).revoke("refresh-jwt");
        assertThat(true).isTrue(); // comportamento é a revogação verificada acima
    }
}
