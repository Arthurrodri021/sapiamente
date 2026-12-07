package com.platform.shared.payment.asaas;

import com.platform.config.AsaasConfig;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkRequest;
import com.platform.shared.payment.asaas.dto.AsaasPaymentLinkResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.function.Supplier;

/**
 * Cliente HTTP fino para a API do Asaas (sandbox/produção).
 * Autenticação via header access_token. Erros do gateway são logados SEM corpo
 * (pode conter dados sensíveis) e convertidos em BusinessException genérica.
 */
@Slf4j
@Component
public class AsaasApi {

    private static final String GATEWAY_ERROR_MESSAGE = "Não foi possível comunicar com o gateway de pagamento";

    private final RestClient restClient;

    public AsaasApi(AsaasConfig config, RestClient.Builder builder) {
        this.restClient = builder
            .baseUrl(config.getBaseUrl())
            .defaultHeader("access_token", config.getApiKey())
            .build();
    }

    public AsaasPaymentLinkResponse createPaymentLink(AsaasPaymentLinkRequest request) {
        try {
            return restClient.post()
                .uri("/paymentLinks")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AsaasPaymentLinkResponse.class);
        } catch (RestClientResponseException e) {
            // Se o pedido incluía callback (retorno automático) e o gateway recusou com 400, o motivo
            // é quase sempre "conta sem site cadastrado" (o Asaas exige um domínio para o callback).
            // Sinaliza para recriar SEM callback — sem depender do texto exato da mensagem (que varia
            // com acentos/encoding/idioma). O retry sem callback distingue esse caso de um 400 real.
            if (request.callback() != null && e.getStatusCode().value() == 400) {
                log.warn("event=asaas_callback_rejected status=400 — recriando o link sem retorno automático "
                    + "(cadastre um site em Minha Conta > Informações para habilitar o auto-redirect)");
                throw new AsaasCallbackNotAllowedException();
            }
            log.error("event=asaas_api_error operation=create_payment_link status={}", e.getStatusCode().value());
            throw BusinessException.badRequest(GATEWAY_ERROR_MESSAGE);
        } catch (RestClientException e) {
            log.error("event=asaas_api_error operation=create_payment_link error={}", e.getClass().getSimpleName());
            throw BusinessException.badRequest(GATEWAY_ERROR_MESSAGE);
        }
    }

    public AsaasPaymentLinkResponse getPaymentLink(String paymentLinkId) {
        return execute("get_payment_link", () -> restClient.get()
            .uri("/paymentLinks/{id}", paymentLinkId)
            .retrieve()
            .body(AsaasPaymentLinkResponse.class));
    }

    public void deleteSubscription(String providerSubscriptionId) {
        execute("delete_subscription", () -> restClient.delete()
            .uri("/subscriptions/{id}", providerSubscriptionId)
            .retrieve()
            .toBodilessEntity());
    }

    private <T> T execute(String operation, Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException e) {
            // Não logar o body: respostas de erro do gateway podem conter dados sensíveis.
            log.error("event=asaas_api_error operation={} status={}", operation, e.getStatusCode().value());
            throw BusinessException.badRequest(GATEWAY_ERROR_MESSAGE);
        } catch (RestClientException e) {
            log.error("event=asaas_api_error operation={} error={}", operation, e.getClass().getSimpleName());
            throw BusinessException.badRequest(GATEWAY_ERROR_MESSAGE);
        }
    }
}
