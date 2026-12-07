package com.platform.modules.auth;

import com.platform.modules.auth.dto.AppHandoffDtos.AppHandoffResponse;
import com.platform.modules.auth.dto.LoginResponse;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.security.JwtService;
import com.platform.shared.security.TokenHasher;
import com.platform.shared.security.UserDetailsServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppHandoffServiceTest {

    @Mock AppHandoffCodeRepository repository;
    @Mock UserRepository userRepository;
    @Mock UserDetailsServiceImpl userDetailsService;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock PlanResolverService planResolverService;
    @InjectMocks AppHandoffService service;

    private final UUID userId = UUID.randomUUID();

    private User user(String status, Instant verifiedAt) {
        return User.builder().id(userId).name("Ana").email("ana@x.com")
            .status(status).emailVerifiedAt(verifiedAt).roles(new HashSet<>()).build();
    }

    @Test
    void create_storesOnlyHashWithShortExpiry() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user("ACTIVE", Instant.now())));

        AppHandoffResponse resp = service.create("ana@x.com");

        ArgumentCaptor<AppHandoffCode> captor = ArgumentCaptor.forClass(AppHandoffCode.class);
        verify(repository).save(captor.capture());
        AppHandoffCode saved = captor.getValue();
        assertThat(resp.code()).hasSizeGreaterThanOrEqualTo(40);
        assertThat(saved.getTokenHash()).isEqualTo(TokenHasher.hash(resp.code())).isNotEqualTo(resp.code());
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getExpiresAt()).isBefore(Instant.now().plusSeconds(181));
        assertThat(resp.expiresInSeconds()).isEqualTo(120);
    }

    @Test
    void redeem_validCode_issuesSessionAndMarksUsed() {
        AppHandoffCode code = AppHandoffCode.builder().tokenHash(TokenHasher.hash("abc"))
            .userId(userId).expiresAt(Instant.now().plusSeconds(60)).build();
        when(repository.findByTokenHash(TokenHasher.hash("abc"))).thenReturn(Optional.of(code));
        User u = user("ACTIVE", Instant.now());
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        UserDetails details = mock(UserDetails.class);
        when(userDetailsService.loadUserByUsername("ana@x.com")).thenReturn(details);
        when(jwtService.generateAccessToken(details)).thenReturn("access");
        when(refreshTokenService.issue(u, details)).thenReturn("refresh");
        when(planResolverService.resolveActivePlanId(userId)).thenReturn("free");

        LoginResponse resp = service.redeem("abc");

        assertThat(resp.accessToken()).isEqualTo("access");
        assertThat(resp.refreshToken()).isEqualTo("refresh");
        assertThat(resp.user().email()).isEqualTo("ana@x.com");
        assertThat(code.getUsedAt()).isNotNull();
    }

    @Test
    void redeem_usedOrExpiredOrUnknown_isRejected() {
        AppHandoffCode used = AppHandoffCode.builder().tokenHash("h1").userId(userId)
            .expiresAt(Instant.now().plusSeconds(60)).usedAt(Instant.now()).build();
        AppHandoffCode expired = AppHandoffCode.builder().tokenHash("h2").userId(userId)
            .expiresAt(Instant.now().minusSeconds(1)).build();
        when(repository.findByTokenHash(TokenHasher.hash("used"))).thenReturn(Optional.of(used));
        when(repository.findByTokenHash(TokenHasher.hash("old"))).thenReturn(Optional.of(expired));
        when(repository.findByTokenHash(TokenHasher.hash("nope"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redeem("used")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.redeem("old")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.redeem("nope")).isInstanceOf(BusinessException.class);
        verify(refreshTokenService, never()).issue(any(), any());
    }

    @Test
    void redeem_suspendedAccount_getsNoSession() {
        AppHandoffCode code = AppHandoffCode.builder().tokenHash(TokenHasher.hash("abc"))
            .userId(userId).expiresAt(Instant.now().plusSeconds(60)).build();
        when(repository.findByTokenHash(TokenHasher.hash("abc"))).thenReturn(Optional.of(code));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user("INACTIVE", Instant.now())));

        assertThatThrownBy(() -> service.redeem("abc")).isInstanceOf(BusinessException.class);
        verify(refreshTokenService, never()).issue(any(), any());
    }
}
