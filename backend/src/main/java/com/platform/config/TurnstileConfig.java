package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração do Cloudflare Turnstile (proteção anti-bot dos fluxos de auth).
 *
 * secret em branco => Turnstile desativado (no-op): dev e o perfil {@code test} sobem sem
 * validação, espelhando o padrão de Asaas/Brevo/R2. Só "aperta" quando o secret está
 * presente em produção.
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.turnstile")
public class TurnstileConfig {

    /** Secret key do widget Turnstile (privada). NUNCA deve ser logada. */
    private String secret = "";

    /** Endpoint de verificação do token (siteverify da Cloudflare). */
    private String verifyUrl = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    public boolean isEnabled() {
        return !secret.isBlank();
    }
}
