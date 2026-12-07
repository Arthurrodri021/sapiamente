package com.platform.shared.security.turnstile;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Resposta do siteverify do Cloudflare Turnstile.
 * Campos desconhecidos são ignorados (o payload traz outros metadados como hostname/challenge_ts).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TurnstileVerifyResponse(
    boolean success,
    @JsonProperty("error-codes") List<String> errorCodes
) {}
