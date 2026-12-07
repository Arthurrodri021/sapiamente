package com.platform.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Continuidade de login web → app. */
public final class AppHandoffDtos {

    private AppHandoffDtos() {}

    /** Código de uso único (vai no deep link do app) e validade em segundos. */
    public record AppHandoffResponse(String code, long expiresInSeconds) {}

    /** App troca o código pela sessão (resposta = mesma do login). */
    public record RedeemAppHandoffRequest(@NotBlank @Size(max = 128) String code) {}
}
