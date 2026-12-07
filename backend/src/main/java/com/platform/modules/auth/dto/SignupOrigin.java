package com.platform.modules.auth.dto;

/**
 * Origem do cadastro, capturada pelo frontend quando o visitante chega ao site:
 * parâmetros {@code utm_source/utm_medium/utm_campaign} do link e o site de referência.
 * Todos opcionais; o backend limpa e trunca (ver {@code SignupOriginPolicy}) em vez de rejeitar,
 * para que um link de divulgação malformado nunca impeça um cadastro.
 */
public record SignupOrigin(String source, String medium, String campaign, String referrer) {}
