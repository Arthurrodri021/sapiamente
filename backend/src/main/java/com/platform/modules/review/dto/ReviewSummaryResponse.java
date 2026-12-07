package com.platform.modules.review.dto;

/** Resumo da fila de revisão para o card do dashboard. */
public record ReviewSummaryResponse(long due, long total) {}
