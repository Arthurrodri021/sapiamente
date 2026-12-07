package com.platform.shared.email.brevo;

import com.platform.config.EmailConfig;
import com.platform.shared.email.brevo.dto.BrevoEmailRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Cliente HTTP fino para a API transacional do Brevo.
 * Autenticação via header api-key. Erros são logados SEM corpo (pode conter dados sensíveis)
 * e propagados como RuntimeException — o BrevoEmailProvider decide se o fluxo segue.
 */
@Slf4j
@Component
public class BrevoApi {

    private final RestClient restClient;

    public BrevoApi(EmailConfig config, RestClient.Builder builder) {
        this.restClient = builder
            .baseUrl(config.getBrevoBaseUrl())
            .defaultHeader("api-key", config.getBrevoApiKey())
            .defaultHeader("accept", "application/json")
            .build();
    }

    /** Dispara um e-mail transacional. Lança RuntimeException em caso de falha. */
    public void send(BrevoEmailRequest request) {
        try {
            restClient.post()
                .uri("/smtp/email")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // Não logar o body: respostas de erro do gateway podem conter dados sensíveis.
            log.error("event=brevo_api_error operation=send status={}", e.getStatusCode().value());
            throw e;
        } catch (RestClientException e) {
            log.error("event=brevo_api_error operation=send error={}", e.getClass().getSimpleName());
            throw e;
        }
    }
}
