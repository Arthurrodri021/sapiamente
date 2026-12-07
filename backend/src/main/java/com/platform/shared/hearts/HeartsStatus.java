package com.platform.shared.hearts;

import java.time.Instant;

/**
 * Estado dos corações (vidas) do usuário para a Roleta.
 *
 * @param lives           corações disponíveis agora (Premium sempre = max)
 * @param max             máximo de corações (parametrizável)
 * @param blocked         true quando Free está sem corações (deve ir para /planos)
 * @param resetAt         instante da próxima recarga (null = cheio / Premium)
 * @param secondsToReset  segundos restantes até a recarga (0 = sem janela)
 * @param premium         se o usuário é Premium (não consome corações)
 */
public record HeartsStatus(
    int lives,
    int max,
    boolean blocked,
    Instant resetAt,
    long secondsToReset,
    boolean premium
) {}
