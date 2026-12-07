package com.platform.modules.profile.dto;

/**
 * Troca da seção de estudo (módulo) pelo seletor da Trilha de progresso.
 * {@code section} = id da seção ({@code VESTIBULAR}, {@code OAB}, ...) ou vazio para limpar.
 */
public record SetSectionRequest(String section) {}
