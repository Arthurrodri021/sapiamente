package com.platform.shared.hearts;

import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class HeartsServiceTest {

    @Mock SettingsService settings;
    @Mock UserProgressRepository progressRepository;
    @Mock PlanResolverService planResolver;
    @InjectMocks HeartsService heartsService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        // max=5, interval=5 (getInt devolve o default passado)
        when(settings.getInt(anyString(), anyInt())).thenAnswer(inv -> inv.getArgument(1));
    }

    private UserProgress progress(int lives, Instant resetAt) {
        return UserProgress.builder().user(user).lives(lives).heartsResetAt(resetAt).build();
    }

    @Test
    void free_wrongFromFull_consumesOneAndSchedulesReset() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(5, null);

        HeartsStatus s = heartsService.consumeOnWrong(userId, p);

        assertThat(p.getLives()).isEqualTo(4);
        assertThat(p.getHeartsResetAt()).isNotNull();
        assertThat(s.lives()).isEqualTo(4);
        assertThat(s.blocked()).isFalse();
        assertThat(s.secondsToReset()).isGreaterThan(0);
        verify(progressRepository).save(p);
    }

    @Test
    void free_wrongToZero_blocksWithCountdown() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(1, Instant.now().plusSeconds(3600));

        HeartsStatus s = heartsService.consumeOnWrong(userId, p);

        assertThat(p.getLives()).isZero();
        assertThat(s.blocked()).isTrue();
        assertThat(s.secondsToReset()).isGreaterThan(0);
    }

    @Test
    void premium_wrong_doesNotConsume() {
        when(planResolver.isPremium(userId)).thenReturn(true);
        UserProgress p = progress(2, null);

        HeartsStatus s = heartsService.consumeOnWrong(userId, p);

        assertThat(p.getLives()).isEqualTo(2);     // saldo intacto
        assertThat(s.lives()).isEqualTo(5);        // premium = sempre cheio
        assertThat(s.premium()).isTrue();
        assertThat(s.blocked()).isFalse();
        verify(progressRepository, never()).save(any());
    }

    @Test
    void status_windowElapsed_consideredRefilled() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(0, Instant.now().minusSeconds(10));

        HeartsStatus s = heartsService.status(userId, p);

        assertThat(s.lives()).isEqualTo(5);
        assertThat(s.blocked()).isFalse();
        assertThat(s.resetAt()).isNull();
    }

    @Test
    void status_freeWithHearts_notBlockedAndExposesCountdown() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(3, Instant.now().plusSeconds(3600));

        HeartsStatus s = heartsService.status(userId, p);

        assertThat(s.lives()).isEqualTo(3);
        assertThat(s.blocked()).isFalse();
        assertThat(s.secondsToReset()).isGreaterThan(0);
    }

    @Test
    void free_wrongBelowMaxWithoutWindow_stillSchedulesWindow() {
        // Estado órfão: abaixo do máximo e sem reset_at (ex.: compra parcial antiga).
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(1, null);

        HeartsStatus s = heartsService.consumeOnWrong(userId, p);

        assertThat(p.getLives()).isZero();
        assertThat(p.getHeartsResetAt()).isNotNull();   // antes ficava null → travado sem recarga
        assertThat(s.blocked()).isTrue();
        assertThat(s.secondsToReset()).isGreaterThan(0);
    }

    @Test
    void statusEnsuringWindow_healsOrphanZeroLives() {
        // lives=0 sem janela (estado travado) → agenda agora e persiste.
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(0, null);

        HeartsStatus s = heartsService.statusEnsuringWindow(userId, p);

        assertThat(p.getHeartsResetAt()).isNotNull();
        assertThat(s.blocked()).isTrue();
        assertThat(s.secondsToReset()).isGreaterThan(0);
        verify(progressRepository).save(p);
    }

    @Test
    void statusEnsuringWindow_full_isNoOp() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(5, null);

        HeartsStatus s = heartsService.statusEnsuringWindow(userId, p);

        assertThat(p.getHeartsResetAt()).isNull();
        assertThat(s.secondsToReset()).isZero();
        verify(progressRepository, never()).save(any());
    }

    @Test
    void addPurchased_toMax_clearsWindow() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(0, Instant.now().plusSeconds(7200));

        HeartsStatus s = heartsService.addPurchased(userId, p, 5);

        assertThat(p.getLives()).isEqualTo(5);
        assertThat(p.getHeartsResetAt()).isNull();       // cheio → sem recarga pendente
        assertThat(s.secondsToReset()).isZero();
    }

    @Test
    void addPurchased_partial_keepsWindowForTheRest() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(0, null);

        HeartsStatus s = heartsService.addPurchased(userId, p, 1);

        assertThat(p.getLives()).isEqualTo(1);
        assertThat(p.getHeartsResetAt()).isNotNull();    // ainda < max → mantém janela
        assertThat(s.secondsToReset()).isGreaterThan(0);
    }

    @Test
    void addPurchased_fromFull_exceedsMax() {
        // Regra: prêmio/compra estando cheio PODE exceder o máximo (5 + 1 = 6).
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(5, null);

        HeartsStatus s = heartsService.addPurchased(userId, p, 1);

        assertThat(p.getLives()).isEqualTo(6);        // acumula acima do máximo
        assertThat(p.getHeartsResetAt()).isNull();    // >= max → sem recarga em contagem
        assertThat(s.lives()).isEqualTo(6);
        assertThat(s.secondsToReset()).isZero();
    }

    @Test
    void addPurchased_aboveMax_clearsWindowAndKeepsOverflow() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(4, Instant.now().plusSeconds(7200));

        heartsService.addPurchased(userId, p, 5);

        assertThat(p.getLives()).isEqualTo(9);        // 4+5, sem teto
        assertThat(p.getHeartsResetAt()).isNull();    // >= max → janela limpa (nada em contagem)
    }

    @Test
    void consumeOnWrong_aboveMax_doesNotStartRefill() {
        // Com lives > max a recarga por tempo NÃO conta; só inicia ao cair abaixo do máximo.
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(6, null);

        heartsService.consumeOnWrong(userId, p);    // 6 → 5 (ainda >= max)
        assertThat(p.getLives()).isEqualTo(5);
        assertThat(p.getHeartsResetAt()).isNull();  // sem contagem em 5

        heartsService.consumeOnWrong(userId, p);    // 5 → 4 (abaixo do máximo)
        assertThat(p.getLives()).isEqualTo(4);
        assertThat(p.getHeartsResetAt()).isNotNull(); // agora a recarga começa
    }

    @Test
    void status_windowElapsed_doesNotReduceOverflow() {
        // Saldo acima do máximo com janela vencida (estado defensivo) não é reduzido a max.
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(7, Instant.now().minusSeconds(10));

        HeartsStatus s = heartsService.status(userId, p);

        assertThat(s.lives()).isEqualTo(7);   // nunca reduz um saldo de prêmio/compra
        assertThat(s.resetAt()).isNull();
    }

    @Test
    void applyDueRefill_belowMax_refillsToMaxOnly() {
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress p = progress(2, Instant.now().minusSeconds(10));

        heartsService.applyDueRefill(p);

        assertThat(p.getLives()).isEqualTo(5); // recarga só até o máximo
        assertThat(p.getHeartsResetAt()).isNull();
    }
}
