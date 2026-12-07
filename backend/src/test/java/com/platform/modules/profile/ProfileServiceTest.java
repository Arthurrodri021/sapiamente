package com.platform.modules.profile;

import com.platform.config.RoletaConfig;
import com.platform.modules.auth.RefreshTokenService;
import com.platform.modules.profile.dto.ChangePasswordResponse;
import com.platform.shared.security.JwtService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import com.platform.modules.profile.dto.ChangePasswordRequest;
import com.platform.modules.profile.dto.EmailChangeConfirmRequest;
import com.platform.modules.profile.dto.EmailChangeRequest;
import com.platform.modules.profile.dto.EmailChangeResponse;
import com.platform.modules.profile.dto.UpdateProfileRequest;
import com.platform.modules.profile.dto.UserProfileResponse;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.Role;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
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
class ProfileServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock UserAvatarRepository userAvatarRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EmailProvider emailProvider;
    @Mock EmailChangeTokenStore emailChangeTokenStore;
    @Mock XpService xpService;
    @Mock PlanResolverService planResolverService;
    @Mock RoletaConfig roletaConfig;
    @Mock RefreshTokenService refreshTokenService;
    @Mock JwtService jwtService;
    @Mock UserDetailsService userDetailsService;
    @InjectMocks ProfileService profileService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
            .id(userId).name("Ana").email("ana@x.com")
            .passwordHash("current-hash").emailVerifiedAt(Instant.now())
            .build();
        user.getRoles().add(new Role(1, "STUDENT"));

        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");
        lenient().when(roletaConfig.getMaxLives()).thenReturn(5);
        lenient().when(xpService.today()).thenReturn(java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")));
    }

    // ---------- getProfile ----------

    @Test
    void getProfile_exposesGamificationFields() {
        UserProgress progress = UserProgress.builder()
            .user(user).xp(1000).level(2).streakDays(3).coins(42).lives(4)
            .build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));

        UserProfileResponse response = profileService.getProfile("ana@x.com");

        // Recompensa diária deixou de ser aplicada aqui (PD-4: coleta explícita via /api/rewards/claim).
        assertThat(response.name()).isEqualTo("Ana");
        assertThat(response.plan()).isEqualTo("free");
        assertThat(response.coins()).isEqualTo(42);
        assertThat(response.lives()).isEqualTo(4);
        assertThat(response.livesMax()).isEqualTo(5);
        assertThat(response.xpToNextLevel()).isEqualTo(1500);  // 2500 − 1000
        assertThat(response.levelThreshold()).isEqualTo(1700); // 2500 − 800
        assertThat(response.emailVerified()).isTrue();
        assertThat(response.roles()).containsExactly("STUDENT");
    }

    @Test
    void getProfile_withAvatar_setsHasAvatarTrue() {
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(userAvatarRepository.existsById(userId)).thenReturn(true);

        UserProfileResponse response = profileService.getProfile("ana@x.com");

        assertThat(response.hasAvatar()).isTrue();
    }

    @Test
    void getProfile_withoutAvatar_setsHasAvatarFalse() {
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(userAvatarRepository.existsById(userId)).thenReturn(false);

        UserProfileResponse response = profileService.getProfile("ana@x.com");

        assertThat(response.hasAvatar()).isFalse();
    }

    @Test
    void getProfile_reflectsTermsAcceptanceByVersion() {
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));

        // Sem versão gravada → ainda não aceitou
        assertThat(profileService.getProfile("ana@x.com").termsAccepted()).isFalse();

        // Versão vigente gravada → aceitou
        user.setTermsVersion(com.platform.shared.legal.TermsPolicy.CURRENT_VERSION);
        assertThat(profileService.getProfile("ana@x.com").termsAccepted()).isTrue();

        // Versão antiga → volta a exigir aceite
        user.setTermsVersion("0.0-antiga");
        assertThat(profileService.getProfile("ana@x.com").termsAccepted()).isFalse();
    }

    @Test
    void acceptTerms_setsVersionAndTimestamp_andReturnsAccepted() {
        when(userRepository.save(user)).thenReturn(user);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));

        UserProfileResponse response = profileService.acceptTerms("ana@x.com");

        assertThat(response.termsAccepted()).isTrue();
        assertThat(user.getTermsVersion())
            .isEqualTo(com.platform.shared.legal.TermsPolicy.CURRENT_VERSION);
        assertThat(user.getTermsAcceptedAt()).isNotNull();
        verify(userRepository).save(user);
    }

    @Test
    void getProfile_unknownUser_isNotFound() {
        when(userRepository.findByEmail("ghost@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getProfile("ghost@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- updateProfile ----------

    @Test
    void updateProfile_changesNameAndPersists() {
        when(userRepository.save(user)).thenReturn(user);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));

        UserProfileResponse response =
            profileService.updateProfile("ana@x.com", new UpdateProfileRequest("Ana Maria"));

        assertThat(response.name()).isEqualTo("Ana Maria");
        assertThat(user.getName()).isEqualTo("Ana Maria");
        verify(userRepository).save(user);
    }

    // ---------- changePassword ----------

    @Test
    void changePassword_wrongCurrentPassword_isBadRequest_andNothingIsSaved() {
        when(passwordEncoder.matches("errada", "current-hash")).thenReturn(false);

        assertThatThrownBy(() -> profileService.changePassword("ana@x.com",
                new ChangePasswordRequest("errada", "Nova-senha1")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(emailProvider);
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void changePassword_newPasswordEqualToCurrent_isBadRequest() {
        when(passwordEncoder.matches("Senha-atual1", "current-hash")).thenReturn(true);

        assertThatThrownBy(() -> profileService.changePassword("ana@x.com",
                new ChangePasswordRequest("Senha-atual1", "Senha-atual1")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userRepository, never()).save(any());
    }

    @Test
    void changePassword_success_encodesPersistsAndNotifies() {
        when(passwordEncoder.matches("Senha-atual1", "current-hash")).thenReturn(true);
        when(passwordEncoder.matches("Nova-senha1", "current-hash")).thenReturn(false);
        when(passwordEncoder.encode("Nova-senha1")).thenReturn("new-hash");

        UserDetails details = mock(UserDetails.class);
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(details);
        when(refreshTokenService.issue(user, details)).thenReturn("new-refresh");
        when(jwtService.generateAccessToken(details)).thenReturn("new-access");

        ChangePasswordResponse res = profileService.changePassword("ana@x.com",
            new ChangePasswordRequest("Senha-atual1", "Nova-senha1"));

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(userRepository).save(user);
        verify(emailProvider).sendPasswordChanged("ana@x.com");
        // Todas as sessões caem (inclusive refresh roubado) e só a atual recebe um par novo.
        var order = inOrder(refreshTokenService);
        order.verify(refreshTokenService).revokeAllForUser(user);
        order.verify(refreshTokenService).issue(user, details);
        assertThat(res.accessToken()).isEqualTo("new-access");
        assertThat(res.refreshToken()).isEqualTo("new-refresh");
    }

    // ---------- requestEmailChange ----------

    @Test
    void requestEmailChange_wrongPassword_isBadRequest() {
        when(passwordEncoder.matches("errada", "current-hash")).thenReturn(false);

        assertThatThrownBy(() -> profileService.requestEmailChange("ana@x.com",
                new EmailChangeRequest("nova@x.com", "errada")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(emailChangeTokenStore);
    }

    @Test
    void requestEmailChange_sameEmailIgnoringCase_isBadRequest() {
        when(passwordEncoder.matches("Senha1", "current-hash")).thenReturn(true);

        assertThatThrownBy(() -> profileService.requestEmailChange("ana@x.com",
                new EmailChangeRequest("ANA@X.COM", "Senha1")))
            .isInstanceOf(BusinessException.class);

        verifyNoInteractions(emailChangeTokenStore);
    }

    @Test
    void requestEmailChange_targetEmailAlreadyInUse_returnsGenericSuccessWithoutSendingAnything() {
        when(passwordEncoder.matches("Senha1", "current-hash")).thenReturn(true);
        when(userRepository.findByEmail("ocupado@x.com"))
            .thenReturn(Optional.of(User.builder().email("ocupado@x.com").build()));

        EmailChangeResponse response = profileService.requestEmailChange("ana@x.com",
            new EmailChangeRequest("ocupado@x.com", "Senha1"));

        // Anti-enumeração: mesma resposta do fluxo de sucesso
        assertThat(response.message()).isEqualTo("Se o endereço for válido, um link de verificação foi enviado.");
        verify(emailChangeTokenStore, never()).save(anyString(), anyString(), anyString(), any());
        verify(emailProvider, never()).sendEmailChangeVerification(anyString(), anyString());
    }

    @Test
    void requestEmailChange_success_savesTokenAndSendsVerificationToNewAddress() {
        when(passwordEncoder.matches("Senha1", "current-hash")).thenReturn(true);
        when(userRepository.findByEmail("nova@x.com")).thenReturn(Optional.empty());

        EmailChangeResponse response = profileService.requestEmailChange("ana@x.com",
            new EmailChangeRequest("nova@x.com", "Senha1"));

        assertThat(response.message()).isEqualTo("Se o endereço for válido, um link de verificação foi enviado.");
        verify(emailChangeTokenStore).save(anyString(), eq("ana@x.com"), eq("nova@x.com"), any(Instant.class));
        verify(emailProvider).sendEmailChangeVerification(eq("nova@x.com"), anyString());
    }

    // ---------- confirmEmailChange ----------

    @Test
    void confirmEmailChange_invalidToken_isBadRequest() {
        when(emailChangeTokenStore.findByToken("bad")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.confirmEmailChange(new EmailChangeConfirmRequest("bad")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userRepository, never()).save(any());
    }

    @Test
    void confirmEmailChange_newEmailTakenMeanwhile_isConflict_consumesTokenAndChangesNothing() {
        when(emailChangeTokenStore.findByToken("tok")).thenReturn(Optional.of(
            new EmailChangeTokenStore.Entry("ana@x.com", "nova@x.com", Instant.now().plusSeconds(3600))));
        // E-mail cadastrado por outra conta entre a solicitação e a confirmação
        when(userRepository.existsByEmail("nova@x.com")).thenReturn(true);

        assertThatThrownBy(() -> profileService.confirmEmailChange(new EmailChangeConfirmRequest("tok")))
            .isInstanceOf(BusinessException.class)
            .hasMessage("E-mail já está em uso")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);

        // Token consumido mesmo no conflito, para impedir reuso do link
        verify(emailChangeTokenStore).consume("tok");
        assertThat(user.getEmail()).isEqualTo("ana@x.com");
        verify(userRepository, never()).save(any());
        verify(emailProvider, never()).sendEmailChangeNotification(anyString(), anyString());
    }

    @Test
    void confirmEmailChange_validToken_updatesEmailConsumesTokenAndNotifiesOldAddress() {
        when(emailChangeTokenStore.findByToken("tok")).thenReturn(Optional.of(
            new EmailChangeTokenStore.Entry("ana@x.com", "nova@x.com", Instant.now().plusSeconds(3600))));

        EmailChangeResponse response =
            profileService.confirmEmailChange(new EmailChangeConfirmRequest("tok"));

        assertThat(user.getEmail()).isEqualTo("nova@x.com");
        assertThat(response.message()).contains("E-mail alterado com sucesso");
        verify(userRepository).save(user);
        verify(emailChangeTokenStore).consume("tok");
        verify(emailProvider).sendEmailChangeNotification("ana@x.com", "nova@x.com");
    }
}
