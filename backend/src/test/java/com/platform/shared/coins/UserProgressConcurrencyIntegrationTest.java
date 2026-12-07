package com.platform.shared.coins;

import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Double-spend (auditoria A3): duas requisições leem o mesmo saldo e debitam. Sem @Version, a
 * segunda sobrescrevia a primeira e as duas compras passavam pelo preço de uma.
 */
@SpringBootTest
@ActiveProfiles("test")
class UserProgressConcurrencyIntegrationTest {

    @Autowired UserRepository userRepository;
    @Autowired UserProgressRepository progressRepository;
    @Autowired CoinService coinService;
    @Autowired TransactionTemplate tx;

    @Test
    void secondConcurrentDebitOnStaleBalance_isRejected_andBalanceIsDebitedOnce() {
        UUID progressId = tx.execute(st -> {
            User u = userRepository.save(User.builder()
                .name("Ana").email("race-" + UUID.randomUUID() + "@x.com").passwordHash("h").build());
            return progressRepository.save(UserProgress.builder().user(u).coins(150).build()).getId();
        });

        // Duas "requisições" carregam o mesmo estado (saldo 150) antes de qualquer uma gravar.
        UserProgress first = tx.execute(st -> progressRepository.findById(progressId).orElseThrow());
        UserProgress second = tx.execute(st -> progressRepository.findById(progressId).orElseThrow());

        tx.executeWithoutResult(st -> {
            coinService.debit(first, 150, CoinService.TYPE_HEARTS_PURCHASE, "req-1");
            progressRepository.save(first);
        });

        assertThatThrownBy(() -> tx.executeWithoutResult(st -> {
            coinService.debit(second, 150, CoinService.TYPE_HEARTS_PURCHASE, "req-2");
            progressRepository.save(second);
        })).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        Integer coins = tx.execute(st -> progressRepository.findById(progressId).orElseThrow().getCoins());
        assertThat(coins).isZero();
    }
}
