package com.platform.shared.security.turnstile;

import com.platform.config.TurnstileConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente do siteverify do Cloudflare Turnstile (corpo form-urlencoded).
 *
 * Separado do {@link TurnstileService} para ser mockável nos testes (mesmo padrão de
 * BrevoApi/AsaasApi — a camada RestClient nunca é testada isoladamente).
 */
@Slf4j
@Component
public class TurnstileApi {

    private final RestClient restClient;
    private final TurnstileConfig config;

    public TurnstileApi(TurnstileConfig config, RestClient.Builder builder) {
        this.config = config;
        this.restClient = builder.build();
    }

    /**
     * Valida o token no siteverify da Cloudflare.
     *
     * @return {@code true} se o token é válido; {@code false} se a Cloudflare responder
     *         "inválido". Em falha de REDE ao falar com a Cloudflare, faz <b>fail-open</b>
     *         (true) para não derrubar o login por indisponibilidade do verificador — o
     *         rate limit e o WAF da borda seguem protegendo.
     */
    public boolean verify(String token, String remoteIp) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", config.getSecret());
        form.add("response", token);
        if (remoteIp != null && !remoteIp.isBlank() && !"unknown".equals(remoteIp)) {
            form.add("remoteip", remoteIp);
        }
        try {
            TurnstileVerifyResponse res = restClient.post()
                .uri(config.getVerifyUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TurnstileVerifyResponse.class);
            boolean ok = res != null && res.success();
            if (!ok) {
                log.warn("event=turnstile_verify_failed errors={}",
                    res == null ? "null" : res.errorCodes());
            }
            return ok;
        } catch (RestClientException e) {
            log.error("event=turnstile_verify_error error={}", e.getClass().getSimpleName());
            return true; // fail-open em erro de rede (não bloquear auth por indisponibilidade)
        }
    }
}
