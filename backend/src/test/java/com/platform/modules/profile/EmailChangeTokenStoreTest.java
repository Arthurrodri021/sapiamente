package com.platform.modules.profile;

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
class EmailChangeTokenStoreTest {

    @Mock EmailChangeTokenRepository repository;
    @InjectMocks EmailChangeTokenStore store;

    private EmailChangeToken stored(String token, Instant expiresAt, Instant usedAt) {
        return EmailChangeToken.builder()
            .tokenHash(TokenHasher.hash(token))
            .currentEmail("antiga@x.com")
            .newEmail("nova@x.com")
            .expiresAt(expiresAt)
            .usedAt(usedAt)
            .build();
    }

    @Test
    void save_persistsOnlySha256HashWithBothEmails() {
        store.save("plain", "antiga@x.com", "nova@x.com", Instant.now().plus(24, ChronoUnit.HOURS));

        ArgumentCaptor<EmailChangeToken> captor = ArgumentCaptor.forClass(EmailChangeToken.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash())
            .isEqualTo(TokenHasher.hash("plain"))
            .isNotEqualTo("plain");
        assertThat(captor.getValue().getCurrentEmail()).isEqualTo("antiga@x.com");
        assertThat(captor.getValue().getNewEmail()).isEqualTo("nova@x.com");
    }

    @Test
    void findByToken_validToken_returnsEntryWithBothEmails() {
        when(repository.findByTokenHash(TokenHasher.hash("tok")))
            .thenReturn(Optional.of(stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null)));

        Optional<EmailChangeTokenStore.Entry> entry = store.findByToken("tok");

        assertThat(entry).isPresent();
        assertThat(entry.get().currentEmail()).isEqualTo("antiga@x.com");
        assertThat(entry.get().newEmail()).isEqualTo("nova@x.com");
    }

    @Test
    void findByToken_usedOrExpired_isEmpty() {
        when(repository.findByTokenHash(TokenHasher.hash("used")))
            .thenReturn(Optional.of(stored("used", Instant.now().plus(1, ChronoUnit.HOURS), Instant.now())));
        when(repository.findByTokenHash(TokenHasher.hash("expired")))
            .thenReturn(Optional.of(stored("expired", Instant.now().minus(1, ChronoUnit.MINUTES), null)));

        assertThat(store.findByToken("used")).isEmpty();
        assertThat(store.findByToken("expired")).isEmpty();
    }

    @Test
    void consume_marksTokenAsUsed() {
        EmailChangeToken token = stored("tok", Instant.now().plus(1, ChronoUnit.HOURS), null);
        when(repository.findByTokenHash(TokenHasher.hash("tok"))).thenReturn(Optional.of(token));

        store.consume("tok");

        assertThat(token.getUsedAt()).isNotNull();
        verify(repository).save(token);
    }
}
