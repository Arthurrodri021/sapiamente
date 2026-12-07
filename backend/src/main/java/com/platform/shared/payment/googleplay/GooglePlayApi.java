package com.platform.shared.payment.googleplay;

import com.platform.config.GooglePlayConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Cliente fino da Google Play Developer API (androidpublisher v3) para assinaturas.
 * Erros são logados sem corpo e convertidos em {@link GooglePlayApiException}.
 */
@Slf4j
@Component
public class GooglePlayApi {

    private final GooglePlayConfig config;
    private final GooglePlayAccessTokenProvider tokenProvider;
    private final RestClient restClient;

    public GooglePlayApi(GooglePlayConfig config, GooglePlayAccessTokenProvider tokenProvider,
                         RestClient.Builder builder) {
        this.config = config;
        this.tokenProvider = tokenProvider;
        this.restClient = builder.baseUrl(config.getApiBaseUrl()).build();
    }

    /** purchases.subscriptionsv2.get — estado atual da assinatura ligada ao token. */
    public GooglePlaySubscription getSubscription(String purchaseToken) {
        return execute("get_subscription", () -> restClient.get()
            .uri("/applications/{pkg}/purchases/subscriptionsv2/tokens/{token}",
                config.getPackageName(), purchaseToken)
            .header("Authorization", "Bearer " + tokenProvider.accessToken())
            .retrieve()
            .body(GooglePlaySubscription.class));
    }

    /** purchases.subscriptions.acknowledge — sem isso o Google estorna a compra em 3 dias. */
    public void acknowledgeSubscription(String productId, String purchaseToken) {
        execute("acknowledge_subscription", () -> restClient.post()
            .uri("/applications/{pkg}/purchases/subscriptions/{productId}/tokens/{token}:acknowledge",
                config.getPackageName(), productId, purchaseToken)
            .header("Authorization", "Bearer " + tokenProvider.accessToken())
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of())
            .retrieve()
            .toBodilessEntity());
    }

    private <T> T execute(String operation, Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("event=google_play_api_error operation={} status={}", operation, status);
            throw new GooglePlayApiException("Google Play API respondeu " + status, status);
        } catch (RestClientException e) {
            log.error("event=google_play_api_error operation={} error={}", operation, e.getClass().getSimpleName());
            throw new GooglePlayApiException("Falha de comunicação com o Google Play", e);
        }
    }
}
