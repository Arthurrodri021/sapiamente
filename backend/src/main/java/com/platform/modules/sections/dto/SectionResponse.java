package com.platform.modules.sections.dto;

/**
 * Item do catálogo de seções de estudo (PD-3) exposto em {@code GET /api/sections}.
 * {@code available} = há conteúdo (trilhas/questões) para esta seção; quando falso, o seletor
 * da Trilha de progresso mostra o módulo como bloqueado.
 */
public record SectionResponse(String id, String label, boolean available) {}
