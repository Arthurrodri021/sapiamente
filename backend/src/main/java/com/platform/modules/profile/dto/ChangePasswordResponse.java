package com.platform.modules.profile.dto;

/**
 * Resposta da troca de senha. A troca revoga TODAS as sessões (refresh tokens) do usuário — inclusive
 * uma eventualmente roubada —, então devolve um par novo para manter conectado só quem trocou.
 * Clientes antigos que ignoram os tokens seguem funcionando até o access token expirar.
 */
public record ChangePasswordResponse(String message, String accessToken, String refreshToken) {}
