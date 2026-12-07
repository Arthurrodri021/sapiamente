package com.platform.modules.survival.dto;

/**
 * Resultado de responder uma questão da Morte Súbita.
 * <ul>
 *   <li>{@code correct} true + {@code gameOver} false → acertou; segue com {@code nextQuestion};</li>
 *   <li>{@code correct} false + {@code gameOver} true → errou (morte súbita): rodada encerrada,
 *       {@code streak} é a ofensiva final e {@code rank} a posição no ranking do ciclo;</li>
 *   <li>{@code victory} true → acabaram as questões disponíveis (sobreviveu a todas).</li>
 * </ul>
 * {@code correctOptionId} sempre traz a alternativa certa da questão respondida (para feedback).
 */
public record SurvivalAnswerResponse(
    boolean correct,
    int streak,
    boolean gameOver,
    boolean victory,
    String correctOptionId,
    SurvivalQuestion nextQuestion,
    Integer rank
) {}
