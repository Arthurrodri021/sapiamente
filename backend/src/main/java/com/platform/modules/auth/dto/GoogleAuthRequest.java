package com.platform.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** {@code origin} = origem do cadastro (divulgação), usada só quando o login Google cria a conta. */
public record GoogleAuthRequest(@NotBlank String idToken, SignupOrigin origin) {
    public GoogleAuthRequest(String idToken) {
        this(idToken, null);
    }
}
