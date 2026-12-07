package com.platform.modules.auth;

import com.platform.modules.auth.dto.GoogleAuthRequest;
import com.platform.modules.auth.dto.LoginResponse;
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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    @Mock JwtDecoder googleJwtDecoder;
    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock UserDetailsServiceImpl userDetailsService;
    @Mock EmailProvider emailProvider;
    @Mock PlanResolverService planResolverService;
    @Mock UserDetails userDetails;
    @InjectMocks GoogleAuthService googleAuthService;

    private final UUID userId = UUID.randomUUID();

    private Jwt googleJwt(String email, Boolean verified, String name) {
        Jwt.Builder builder = Jwt.withTokenValue("id-token").header("alg", "RS256");
        if (email != null) builder.claim("email", email);
        if (verified != null) builder.claim("email_verified", verified);
        if (name != null) builder.claim("name", name);
        builder.claim("sub", "google-sub");
        return builder.build();
    }

    @Test
    void googleAuth_invalidToken_isBadRequest_andTouchesNoUser() {
        when(googleJwtDecoder.decode("broken")).thenThrow(new JwtException("invalid signature"));

        assertThatThrownBy(() -> googleAuthService.googleAuth(new GoogleAuthRequest("broken")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(userRepository, refreshTokenService, jwtService);
    }

    @Test
    void googleAuth_unverifiedGoogleEmail_isBadRequest() {
        when(googleJwtDecoder.decode("id-token")).thenReturn(googleJwt("ana@x.com", false, "Ana"));

        assertThatThrownBy(() -> googleAuthService.googleAuth(new GoogleAuthRequest("id-token")))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(userRepository);
    }

    @Test
    void googleAuth_missingEmailClaim_isBadRequest() {
        when(googleJwtDecoder.decode("id-token")).thenReturn(googleJwt(null, true, "Ana"));

        assertThatThrownBy(() -> googleAuthService.googleAuth(new GoogleAuthRequest("id-token")))
            .isInstanceOf(BusinessException.class);

        verifyNoInteractions(userRepository);
    }

    @Test
    void googleAuth_existingVerifiedUser_logsInWithoutCreatingAnything() {
        User user = User.builder()
            .id(userId).name("Ana").email("ana@x.com")
            .passwordHash("hash").emailVerifiedAt(Instant.now())
            .build();
        user.getRoles().add(new Role(1, "STUDENT"));

        when(googleJwtDecoder.decode("id-token")).thenReturn(googleJwt("ana@x.com", true, "Ana"));
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(userDetails);
        when(jwtService.generateAccessToken(userDetails)).thenReturn("access-jwt");
        when(refreshTokenService.issue(user, userDetails)).thenReturn("refresh-jwt");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");

        LoginResponse response = googleAuthService.googleAuth(new GoogleAuthRequest("id-token"));

        assertThat(response.accessToken()).isEqualTo("access-jwt");
        assertThat(response.user().email()).isEqualTo("ana@x.com");
        assertThat(response.user().roles()).containsExactly("STUDENT");
        verify(userRepository, never()).save(any());
        verifyNoInteractions(roleRepository, userProgressRepository, emailProvider);
    }

    @Test
    void googleAuth_existingUnverifiedUser_getsEmailMarkedAsVerified() {
        User user = User.builder()
            .id(userId).name("Ana").email("ana@x.com").passwordHash("hash")
            .build(); // emailVerifiedAt == null
        user.getRoles().add(new Role(1, "STUDENT"));

        when(googleJwtDecoder.decode("id-token")).thenReturn(googleJwt("ana@x.com", true, "Ana"));
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(userDetails);
        when(jwtService.generateAccessToken(userDetails)).thenReturn("access-jwt");
        when(refreshTokenService.issue(user, userDetails)).thenReturn("refresh-jwt");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");

        googleAuthService.googleAuth(new GoogleAuthRequest("id-token"));

        assertThat(user.getEmailVerifiedAt()).isNotNull();
        verify(userRepository).save(user);
    }

    @Test
    void googleAuth_newUser_isCreatedWithStudentRoleProgressAndWelcomeEmail() {
        when(googleJwtDecoder.decode("id-token")).thenReturn(googleJwt("nova@x.com", true, "Nova"));
        when(userRepository.findByEmail("nova@x.com")).thenReturn(Optional.empty());
        when(roleRepository.findByName("STUDENT")).thenReturn(Optional.of(new Role(1, "STUDENT")));
        when(passwordEncoder.encode(anyString())).thenReturn("random-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });
        when(userDetailsService.loadUserByUsername("nova@x.com")).thenReturn(userDetails);
        when(jwtService.generateAccessToken(userDetails)).thenReturn("access-jwt");
        when(refreshTokenService.issue(any(), any())).thenReturn("refresh-jwt");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");

        LoginResponse response = googleAuthService.googleAuth(new GoogleAuthRequest("id-token"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User created = captor.getValue();
        assertThat(created.getName()).isEqualTo("Nova");
        assertThat(created.getEmailVerifiedAt()).isNotNull(); // já nasce verificado
        assertThat(created.getRoles()).extracting(Role::getName).containsExactly("STUDENT");

        verify(userProgressRepository).save(any(UserProgress.class));
        verify(emailProvider).sendWelcome("nova@x.com", "Nova");
        assertThat(response.user().id()).isEqualTo(userId.toString());
    }
}
