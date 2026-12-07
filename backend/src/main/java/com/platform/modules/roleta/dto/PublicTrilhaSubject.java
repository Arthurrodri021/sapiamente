package com.platform.modules.roleta.dto;

/** Disciplina disponível na seleção pública da Trilha (visitante sem login). */
public record PublicTrilhaSubject(
    String subject,
    String name,
    String description,
    String emoji,
    long questionCount
) {}
