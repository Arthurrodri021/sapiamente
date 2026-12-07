package com.platform.modules.powerup.dto;

/** Progresso do Nível da Trilha (per-trilha) exibido no HUD após cada resposta. */
public record TrilhaProgressDto(
    int level,           // nível atual da trilha
    int correctInLevel,  // acertos acumulados dentro do nível atual
    int correctNeeded,   // acertos necessários para subir
    boolean leveledUp,   // subiu de nível nesta resposta
    int globalLevel      // nível global da Trilha (para ranking futuro)
) {}
