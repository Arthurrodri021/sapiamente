package com.platform.modules.marathon.dto;

/**
 * Resultado de responder na Maratona. Acerto → soma {@code pointsGained} (= base × {@code multiplier})
 * ao ranking cumulativo e sobe o {@code combo}; erro → {@code combo} volta a 0 (a sessão NÃO encerra).
 * {@code correctOptionId} traz a alternativa certa (feedback) e {@code nextQuestion} a próxima (endless).
 */
public record MarathonAnswerResponse(
    boolean correct,
    String correctOptionId,
    int combo,
    double multiplier,
    long pointsGained,
    long sessionPoints,
    MarathonQuestion nextQuestion
) {}
