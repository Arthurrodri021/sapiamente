package com.platform.modules.marathon.dto;

/**
 * Estado de uma sessão de Maratona em andamento: identificador, pontos e combo atuais, o
 * multiplicador vigente e a questão pendente. Retornado ao iniciar (ou retomar) a sessão.
 */
public record MarathonStateResponse(
    String sessionId,
    long sessionPoints,
    int combo,
    double multiplier,
    MarathonQuestion question
) {}
