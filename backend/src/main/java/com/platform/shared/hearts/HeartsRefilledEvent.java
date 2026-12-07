package com.platform.shared.hearts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Publicado pelo {@link HeartsRefillJob} (após o commit) com os usuários cuja recarga de corações
 * por TEMPO acabou de completar — consumido pelo lembrete push "Seus corações recarregaram".
 *
 * @param refills usuário + instante em que a janela de recarga venceu (identifica a janela, usado no dedup)
 */
public record HeartsRefilledEvent(List<Refill> refills) {

    public record Refill(UUID userId, Instant windowEndedAt) {}
}
