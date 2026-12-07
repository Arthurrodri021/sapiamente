package com.platform.modules.roleta.dto;

import java.util.List;

public record TrilhaItem(
    String id,
    String name,
    String description,
    String emoji,
    long questionCount,
    double progressPercent,
    int requiredLevel,
    boolean locked,
    boolean hasActiveSession,
    /** Área da trilha (LINGUAGENS | HUMANAS | EXATAS) ou "" quando não classificada — filtro "Área". */
    String area,
    /** Famílias de prova (ENEM, FUVEST...) presentes nesta trilha — alimenta o filtro "Prova". */
    List<String> examTypes,
    /** Contagem de questões por dificuldade — alimenta o filtro "Dificuldade". */
    long easyCount,
    long mediumCount,
    long hardCount,
    /** Gate da roleta: "FREE" (todos) ou "PREMIUM" (só assinantes). Trilhas por subject = "FREE". */
    String planGate,
    /** true quando a roleta é PREMIUM e o usuário não é assinante (distinto do lock de trilha). */
    boolean premiumLocked,
    /** XP total exigido para desbloquear esta trilha (limiar por posição). 0 = sempre liberada. */
    int unlockXp,
    /** XP que ainda falta para desbloquear (0 quando já liberada) — alimenta a barra de progresso. */
    int xpToUnlock,
    /** Seção de estudo da trilha (ENEM, VESTIBULAR, ...) derivada das famílias de prova, ou "" — filtro "Seção". */
    String section,
    /** true = "Trilha Infinita" (todas as questões de um tipo de prova, todas as matérias/dificuldades).
     *  O front mostra o símbolo de infinito animado no lugar do emoji. */
    boolean infinite
) {}
