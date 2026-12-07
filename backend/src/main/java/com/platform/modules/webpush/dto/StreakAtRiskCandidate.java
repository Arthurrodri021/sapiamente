package com.platform.modules.webpush.dto;

import java.util.UUID;

/** Candidato ao lembrete "ofensiva em risco": usuário + tamanho da ofensiva. */
public record StreakAtRiskCandidate(UUID userId, int streakDays) {}
