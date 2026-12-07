package com.platform.modules.powerup.dto;

import java.util.List;

/**
 * Resultado da ativação de um power-up durante a partida.
 * Campos preenchidos conforme o efeito:
 *  - skip_question: só {@code type} + {@code remaining}
 *  - reveal_answer: {@code correctOptionId} + {@code comment}
 *  - remove_wrong:  {@code hiddenOptionIds} (3 alternativas erradas a ocultar)
 *  - extra_heart:   {@code lives} (novo total de corações — só Free)
 */
public record ActivatePowerUpResponse(
    String type,                  // código do power-up ativado
    int remaining,                // quantidade restante no inventário
    String correctOptionId,       // reveal_answer
    String comment,               // reveal_answer (explicação da correta)
    List<String> hiddenOptionIds, // remove_wrong
    Integer lives                 // extra_heart
) {}
