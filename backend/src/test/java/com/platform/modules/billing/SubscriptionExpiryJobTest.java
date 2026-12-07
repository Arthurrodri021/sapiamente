package com.platform.modules.billing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionExpiryJobTest {

    @Mock SubscriptionRepository subscriptionRepository;

    @InjectMocks SubscriptionExpiryJob job;

    @Test
    void expireDue_delegaParaOFlipComInstantePresente() {
        when(subscriptionRepository.expireActiveSubscriptionsPast(any(Instant.class))).thenReturn(3);

        Instant before = Instant.now();
        job.expireDue();
        Instant after = Instant.now();

        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(subscriptionRepository).expireActiveSubscriptionsPast(captor.capture());
        // O corte usado é "agora" (entre o início e o fim da execução).
        assertThat(captor.getValue()).isBetween(before, after);
    }

    @Test
    void expireDue_semVencidas_naoLancaErro() {
        when(subscriptionRepository.expireActiveSubscriptionsPast(any(Instant.class))).thenReturn(0);

        job.expireDue(); // nenhuma linha afetada: apenas não loga/propaga erro
        verify(subscriptionRepository).expireActiveSubscriptionsPast(any(Instant.class));
    }
}
