package com.platform.modules.auth;

import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock RefreshTokenRepository repository;
    @Mock JwtService jwtService;
    @Mock UserDetails userDetails;
    @InjectMocks RefreshTokenService service;

    private final User user = User.builder().email("u@x.com").build();

    @Test
    void rotate_validToken_revokesOldAndIssuesNew() {
        RefreshToken stored = RefreshToken.builder()
            .familyId(UUID.randomUUID())
            .expiresAt(Instant.now().plus(1, ChronoUnit.HOURS))
            .build();
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.of(stored));
        when(jwtService.generateRefreshToken(any())).thenReturn("new-token");
        when(jwtService.getRefreshTokenExpirationMs()).thenReturn(3600000L);

        String result = service.rotate("old-token", user, userDetails);

        assertThat(result).isEqualTo("new-token");
        assertThat(stored.getRevokedAt()).isNotNull();           // antigo revogado
        verify(repository, never()).revokeFamily(any(), any());  // sem reuso
        verify(repository, times(2)).save(any(RefreshToken.class)); // antigo + novo
    }

    @Test
    void rotate_reusedRevokedToken_revokesFamilyAndThrows() {
        UUID family = UUID.randomUUID();
        RefreshToken revoked = RefreshToken.builder()
            .familyId(family)
            .expiresAt(Instant.now().plus(1, ChronoUnit.HOURS))
            .revokedAt(Instant.now().minus(1, ChronoUnit.MINUTES))
            .build();
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.rotate("old-token", user, userDetails))
            .isInstanceOf(BusinessException.class);

        verify(repository).revokeFamily(eq(family), any(Instant.class));
        verify(jwtService, never()).generateRefreshToken(any());
    }

    @Test
    void rotate_unknownToken_isForbidden() {
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("old-token", user, userDetails))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void revokeAllForUser_revokesEveryActiveTokenOfTheUser() {
        User owner = User.builder().id(UUID.randomUUID()).email("u@x.com").build();

        service.revokeAllForUser(owner);

        verify(repository).revokeAllByUserId(eq(owner.getId()), any(Instant.class));
    }

    @Test
    void rotate_expiredToken_isForbidden() {
        RefreshToken expired = RefreshToken.builder()
            .familyId(UUID.randomUUID())
            .expiresAt(Instant.now().minus(1, ChronoUnit.MINUTES))
            .build();
        when(repository.findByTokenHash(anyString())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("old-token", user, userDetails))
            .isInstanceOf(BusinessException.class);
        verify(jwtService, never()).generateRefreshToken(any());
    }
}
