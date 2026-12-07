package com.platform.shared.coins;

import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Economia de moedas. Mantém o saldo em cache (user_progress.coins) e o ledger
 * (coin_transactions) consistentes na mesma transação. Saldo nunca fica negativo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CoinService {

    public static final String TYPE_ROLETA_REWARD = "ROLETA_REWARD";
    public static final String TYPE_DAILY_LOGIN = "DAILY_LOGIN";
    public static final String TYPE_CHALLENGE_REWARD = "CHALLENGE_REWARD";
    public static final String TYPE_ACHIEVEMENT_REWARD = "ACHIEVEMENT_REWARD";
    public static final String TYPE_SIMULADO_SPEND = "SIMULADO_SPEND";
    public static final String TYPE_HEARTS_PURCHASE = "HEARTS_PURCHASE";
    public static final String TYPE_PURCHASE = "PURCHASE";
    public static final String TYPE_REFUND = "REFUND";
    public static final String TYPE_ADMIN_ADJUST = "ADMIN_ADJUST";
    public static final String TYPE_COUPON = "COUPON";
    /** Recompensa por anúncio premiado (intersticial premiado da Trilha no app). */
    public static final String TYPE_AD_REWARD = "AD_REWARD";

    private final CoinTransactionRepository transactionRepository;

    /** Credita moedas e registra no ledger. No-op para amount <= 0. Retorna o novo saldo. */
    @Transactional
    public int credit(UserProgress progress, int amount, String type, String reference) {
        if (amount <= 0) return progress.getCoins();
        int newBalance = progress.getCoins() + amount;
        progress.setCoins(newBalance);
        record(progress, amount, type, reference, newBalance);
        log.info("event=coins_credited user_id={} amount={} type={} balance={}",
            progress.getUser().getId(), amount, type, newBalance);
        return newBalance;
    }

    /**
     * Debita moedas. Lança 402 (PAYMENT_REQUIRED) se o saldo for insuficiente.
     * Retorna o novo saldo.
     */
    @Transactional
    public int debit(UserProgress progress, int amount, String type, String reference) {
        if (amount <= 0) return progress.getCoins();
        if (progress.getCoins() < amount) {
            throw BusinessException.paymentRequired("Moedas insuficientes");
        }
        int newBalance = progress.getCoins() - amount;
        progress.setCoins(newBalance);
        record(progress, -amount, type, reference, newBalance);
        log.info("event=coins_debited user_id={} amount={} type={} balance={}",
            progress.getUser().getId(), amount, type, newBalance);
        return newBalance;
    }

    public boolean canAfford(UserProgress progress, int amount) {
        return progress.getCoins() >= amount;
    }

    /** true se já houve um crédito/débito com esta referência (idempotência de webhook de compra). */
    @Transactional(readOnly = true)
    public boolean alreadyProcessed(UUID userId, String reference) {
        return reference != null && transactionRepository.existsByUserIdAndReference(userId, reference);
    }

    @Transactional(readOnly = true)
    public Page<CoinTransaction> history(UUID userId, Pageable pageable) {
        return transactionRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    private void record(UserProgress progress, int signedAmount, String type, String reference, int balanceAfter) {
        transactionRepository.save(CoinTransaction.builder()
            .userId(progress.getUser().getId())
            .amount(signedAmount)
            .type(type)
            .reference(reference)
            .balanceAfter(balanceAfter)
            .build());
    }
}
