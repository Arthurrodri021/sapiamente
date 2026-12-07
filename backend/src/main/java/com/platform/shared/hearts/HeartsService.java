package com.platform.shared.hearts;

import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Corações (vidas) da Roleta para usuários Free.
 *
 * Regras:
 * - Premium nunca perde corações (sempre cheio, sem bloqueio).
 * - Free perde 1 coração por erro; ao chegar a 0, fica bloqueado até a recarga.
 * - Ao gastar o 1º coração estando cheio, agenda a recarga para now + intervalo.
 * - A recarga por TEMPO reabastece apenas ATÉ o máximo (nunca acima, nunca reduz);
 *   aplicada de forma preguiçosa na leitura/consumo e também pelo job {@code HeartsRefillJob}.
 * - Prêmios (recompensa diária, etc.) e compras na loja PODEM exceder o máximo: são
 *   acumuláveis acima de {@code max}. A janela de recarga só existe (conta o tempo)
 *   quando {@code lives < max}; com {@code lives >= max} não há recarga em contagem.
 *
 * Parâmetros (app_settings): {@code gamification.hearts.max},
 * {@code gamification.hearts.reset_interval_minutes}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HeartsService {

    private final SettingsService settings;
    private final UserProgressRepository progressRepository;
    private final PlanResolverService planResolver;

    public int maxHearts() {
        return settings.getInt(SettingKeys.HEARTS_MAX, 5);
    }

    private int resetIntervalMinutes() {
        return settings.getInt(SettingKeys.HEARTS_RESET_INTERVAL_MINUTES, 60);
    }

    /** Custo em moedas de 1 coração avulso. */
    public int buySingleCost() {
        return settings.getInt(SettingKeys.HEARTS_BUY_SINGLE_COST, 50);
    }

    /** Custo em moedas do pacote de corações. */
    public int buyPackCost() {
        return settings.getInt(SettingKeys.HEARTS_BUY_PACK_COST, 200);
    }

    /** Quantidade de corações no pacote. */
    public int buyPackSize() {
        return settings.getInt(SettingKeys.HEARTS_BUY_PACK_SIZE, 5);
    }

    /**
     * Credita corações de prêmio (recompensa diária, etc.) ou de compra na loja.
     * Diferente da recarga por tempo, esta concessão NÃO tem teto: os corações
     * PODEM exceder o máximo (ex.: usuário com 5 ganha 1 → fica com 6). Se o saldo
     * ficar em {@code >= max}, a janela de recarga é limpa (nada em contagem); se ainda
     * ficar abaixo do máximo, mantém/agenda a janela para completar o resto por tempo.
     * NÃO debita moedas — o débito é orquestrado por quem chama. Premium é no-op.
     */
    @Transactional
    public HeartsStatus addPurchased(UUID userId, UserProgress progress, int quantity) {
        if (planResolver.isPremium(userId) || quantity <= 0) {
            return status(userId, progress);
        }
        applyDueRefill(progress);
        int newLives = progress.getLives() + quantity; // sem teto: prêmios/compras acumulam acima do máximo
        progress.setLives(newLives);
        syncRefillWindow(progress);
        progressRepository.save(progress);
        log.info("event=hearts_granted user_id={} quantity={} lives={} reset_at={}",
            userId, quantity, newLives, progress.getHeartsResetAt());
        return status(userId, progress);
    }

    /**
     * Consome 1 coração após um erro (somente Free). Premium é no-op.
     * Persiste a mudança. Retorna o estado resultante.
     */
    @Transactional
    public HeartsStatus consumeOnWrong(UUID userId, UserProgress progress) {
        if (planResolver.isPremium(userId)) {
            return status(userId, progress);
        }
        applyDueRefill(progress);

        if (progress.getLives() > 0) {
            progress.setLives(progress.getLives() - 1);
            // Mantém a invariante: janela de recarga só existe (conta o tempo) com lives < max.
            // Se ainda estiver em >= max (ex.: tinha 6, foi para 5), nenhuma recarga inicia.
            syncRefillWindow(progress);
            progressRepository.save(progress);
            log.info("event=heart_consumed user_id={} lives={} reset_at={}",
                userId, progress.getLives(), progress.getHeartsResetAt());
        }
        return status(userId, progress);
    }

    /**
     * Gasta {@code qty} corações como custo de entrada (ex.: iniciar a Maratona). Premium é no-op.
     * Lança 402 (PAYMENT_REQUIRED) se o saldo (após recarga devida) for insuficiente. Persiste.
     */
    @Transactional
    public HeartsStatus spend(UUID userId, UserProgress progress, int qty) {
        if (planResolver.isPremium(userId) || qty <= 0) {
            return status(userId, progress);
        }
        applyDueRefill(progress);
        if (progress.getLives() < qty) {
            throw BusinessException.paymentRequired("Corações insuficientes");
        }
        progress.setLives(progress.getLives() - qty);
        syncRefillWindow(progress);
        progressRepository.save(progress);
        log.info("event=hearts_spent user_id={} qty={} lives={}", userId, qty, progress.getLives());
        return status(userId, progress);
    }

    /**
     * Estado dos corações garantindo a janela de recarga: se um usuário Free está
     * abaixo do máximo sem janela agendada (estado órfão de versões antigas / compras
     * parciais), agenda agora e persiste. Auto-cura. Premium é no-op.
     */
    @Transactional
    public HeartsStatus statusEnsuringWindow(UUID userId, UserProgress progress) {
        if (planResolver.isPremium(userId)) {
            return status(userId, progress);
        }
        applyDueRefill(progress);
        Instant before = progress.getHeartsResetAt();
        syncRefillWindow(progress);
        if (progress.getHeartsResetAt() != before) {
            progressRepository.save(progress);
            log.info("event=hearts_window_healed user_id={} lives={} reset_at={}",
                userId, progress.getLives(), progress.getHeartsResetAt());
        }
        return status(userId, progress);
    }

    /**
     * Estado atual (sem efeitos colaterais de escrita). Considera a janela vencida
     * como "cheio" para exibição, mesmo antes do job persistir a recarga.
     */
    public HeartsStatus status(UUID userId, UserProgress progress) {
        int max = maxHearts();
        if (planResolver.isPremium(userId)) {
            return new HeartsStatus(max, max, false, null, 0, true);
        }
        Instant resetAt = progress.getHeartsResetAt();
        int lives = progress.getLives();
        if (resetAt != null && !resetAt.isAfter(Instant.now())) {
            lives = Math.max(lives, max);  // janela venceu → reabastecido só até o máximo (nunca reduz saldo de prêmio/compra)
            resetAt = null;
        }
        long secondsToReset = resetAt != null
            ? Math.max(0, Duration.between(Instant.now(), resetAt).getSeconds())
            : 0;
        return new HeartsStatus(lives, max, lives <= 0, resetAt, secondsToReset, false);
    }

    /**
     * Persiste a recarga por TEMPO se a janela já venceu. Reabastece apenas ATÉ o máximo
     * (nunca reduz um saldo acima do máximo vindo de prêmio/compra). Não salva sozinho —
     * usado dentro de transação de escrita.
     */
    public void applyDueRefill(UserProgress progress) {
        Instant resetAt = progress.getHeartsResetAt();
        if (resetAt != null && !resetAt.isAfter(Instant.now())) {
            if (progress.getLives() < maxHearts()) {
                progress.setLives(maxHearts());
            }
            progress.setHeartsResetAt(null);
        }
    }

    /**
     * Mantém a invariante da recarga por tempo: a janela ({@code heartsResetAt}) existe
     * se e somente se {@code lives < max}. Com {@code lives >= max} (inclusive acima do
     * máximo, por prêmio/compra) não há recarga em contagem; abaixo do máximo agenda uma
     * janela se ainda não houver. Não persiste — quem chama salva.
     */
    private void syncRefillWindow(UserProgress progress) {
        if (progress.getLives() >= maxHearts()) {
            progress.setHeartsResetAt(null);
        } else if (progress.getHeartsResetAt() == null) {
            progress.setHeartsResetAt(Instant.now().plus(resetIntervalMinutes(), ChronoUnit.MINUTES));
        }
    }
}
