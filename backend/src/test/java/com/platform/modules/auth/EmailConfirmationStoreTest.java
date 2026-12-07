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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailConfirmationStoreTest {

    @Mock EmailConfirmationTokenRepository repository;
    @InjectMocks EmailConfirmationStore store;

    private EmailConfirmationToken stored(String token, Instant expiresAt, Instant usedAt) {
        return EmailConfirmationToken.builder()
            .tokenHash(TokenHasher.hash(token))
            .email("ana@x.com")
            .expiresAt(expiresAt)
            .usedAt(usedAt)
            .build();
    }

    @Test
    void save_persistsOnlySha256Hash() {
        store.save("plain", "ana@x.com", Instant.now().plus(24, ChronoUnit.HOURS));

        ArgumentCaptor<EmailConfirmationToken> captor = ArgumentCaptor.forClass(EmailConfirmationToken.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash())
            .isEqualTo(TokenHasher.hash("plain"))
            .isNotEqualTo("plain");
    }

    @Test
    void findEmailByToken_validToken_returnsEmail() {
        when(repository.findByTokenHash(TokenHasher.hash("tok")))
            .thenReturn(Optional.of(stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null)));

        assertThat(store.findEmailByToken("tok")).contains("ana@x.com");
    }

    @Test
    void findEmailByToken_usedOrExpired_isEmpty() {
        when(repository.findByTokenHash(TokenHasher.hash("used")))
            .thenReturn(Optional.of(stored("used", Instant.now().plus(1, ChronoUnit.HOURS), Instant.now())));
        when(repository.findByTokenHash(TokenHasher.hash("expired")))
            .thenReturn(Optional.of(stored("expired", Instant.now().minus(1, ChronoUnit.MINUTES), null)));

        assertThat(store.findEmailByToken("used")).isEmpty();
        assertThat(store.findEmailByToken("expired")).isEmpty();
    }

    @Test
    void confirm_marksTokenAsUsed_makingItSingleUse() {
        EmailConfirmationToken token = stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null);
        when(repository.findByTokenHash(TokenHasher.hash("tok"))).thenReturn(Optional.of(token));

        store.confirm("tok");

        assertThat(token.getUsedAt()).isNotNull();
        verify(repository).save(token);
    }
}
