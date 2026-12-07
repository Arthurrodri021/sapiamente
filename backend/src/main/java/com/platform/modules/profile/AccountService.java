package com.platform.modules.profile;

import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.shared.coins.CoinTransactionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Exclusão de conta (hard delete). Remove primeiro os filhos com FK <b>NO ACTION</b>
 * ({@code coin_transactions} e {@code roleta_sessions} — cujas respostas caem por CASCADE no banco)
 * e então o próprio usuário; todo o restante (tentativas + respostas, progresso, preferências,
 * assinaturas, conquistas, papéis, avatar, denúncias, resgates de cupom, refresh tokens,
 * desempenho por matéria e trilha) é removido pelo {@code ON DELETE CASCADE} do banco.
 * {@code contact_messages} tem o {@code user_id} anulado (SET NULL), preservando o histórico.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private final UserRepository userRepository;
    private final CoinTransactionRepository coinTransactionRepository;
    private final RoletaSessionRepository roletaSessionRepository;

    @Transactional
    public void deleteAccount(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
        UUID userId = user.getId();

        // Filhos com FK NO ACTION precisam ser removidos antes do usuário.
        coinTransactionRepository.deleteByUserId(userId);
        roletaSessionRepository.deleteByUserId(userId); // roleta_session_answers cai por CASCADE

        userRepository.delete(user); // demais tabelas caem por ON DELETE CASCADE
        log.info("event=account_deleted user_id={}", userId);
    }
}
