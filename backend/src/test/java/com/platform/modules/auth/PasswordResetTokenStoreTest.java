package com.platform.modules.auth;

import com.platform.shared.security.TokenHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetTokenStoreTest {

    @Mock PasswordResetTokenRepository repository;
    @InjectMocks PasswordResetTokenStore store;

    private PasswordResetToken stored(String token, Instant expiresAt, Instant usedAt) {
        return PasswordResetToken.builder()
            .tokenHash(TokenHasher.hash(token))
            .email("ana@x.com")
            .expiresAt(expiresAt)
            .usedAt(usedAt)
            .build();
    }

    @Test
    void save_persistsOnlySha256Hash_neverThePlainToken() {
        store.save("plain-token", "ana@x.com", Instant.now().plus(1, ChronoUnit.HOURS));

        ArgumentCaptor<PasswordResetToken> captor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash())
            .isEqualTo(TokenHasher.hash("plain-token"))
            .isNotEqualTo("plain-token");
        assertThat(captor.getValue().getEmail()).isEqualTo("ana@x.com");
    }

    @Test
    void findEmailByToken_validUnusedToken_returnsEmail() {
        when(repository.findByTokenHash(TokenHasher.hash("tok")))
            .thenReturn(Optional.of(stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null)));

        assertThat(store.findEmailByToken("tok")).contains("ana@x.com");
    }

    @Test
    void findEmailByToken_usedToken_isEmpty() {
        when(repository.findByTokenHash(TokenHasher.hash("tok")))
            .thenReturn(Optional.of(stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), Instant.now())));

        assertThat(store.findEmailByToken("tok")).isEmpty();
    }

    @Test
    void findEmailByToken_expiredToken_isEmpty() {
        when(repository.findByTokenHash(TokenHasher.hash("tok")))
            .thenReturn(Optional.of(stored("tok", Instant.now().minus(1, ChronoUnit.MINUTES), null)));

        assertThat(store.findEmailByToken("tok")).isEmpty();
    }

    @Test
    void invalidate_marksTokenAsUsed() {
        PasswordResetToken token = stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null);
        when(repository.findByTokenHash(TokenHasher.hash("tok"))).thenReturn(Optional.of(token));

        store.invalidate("tok");

        assertThat(token.getUsedAt()).isNotNull();
        verify(repository).save(token);
    }

    @Test
    void invalidate_unknownToken_isSilent() {
        when(repository.findByTokenHash(TokenHasher.hash("ghost"))).thenReturn(Optional.empty());

        store.invalidate("ghost");

        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
        assertThat(store.findEmailByToken("ghost")).isEmpty();
    }
}
