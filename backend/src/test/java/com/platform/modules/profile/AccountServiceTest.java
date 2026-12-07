package com.platform.modules.profile;

import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.shared.coins.CoinTransactionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock UserRepository userRepository;
    @Mock CoinTransactionRepository coinTransactionRepository;
    @Mock RoletaSessionRepository roletaSessionRepository;

    private AccountService service() {
        return new AccountService(userRepository, coinTransactionRepository, roletaSessionRepository);
    }

    @Test
    void deleteAccount_removesNoActionChildrenThenUser_inOrder() {
        UUID id = UUID.randomUUID();
        User user = User.builder().id(id).email("ana@x.com").name("Ana").passwordHash("h").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));

        service().deleteAccount("ana@x.com");

        // coin_transactions e roleta_sessions (FK NO ACTION) antes do usuário; o resto cai por CASCADE.
        InOrder order = inOrder(coinTransactionRepository, roletaSessionRepository, userRepository);
        order.verify(coinTransactionRepository).deleteByUserId(id);
        order.verify(roletaSessionRepository).deleteByUserId(id);
        order.verify(userRepository).delete(user);
    }

    @Test
    void deleteAccount_userNotFound_throwsAndDeletesNothing() {
        when(userRepository.findByEmail("x@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().deleteAccount("x@x.com"))
            .isInstanceOf(BusinessException.class);

        verify(userRepository, never()).delete(any());
        verify(coinTransactionRepository, never()).deleteByUserId(any());
        verify(roletaSessionRepository, never()).deleteByUserId(any());
    }
}
