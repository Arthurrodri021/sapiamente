package com.platform.shared.payment.googleplay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.config.GooglePlayConfig;
import io.jsonwebtoken.Jwts;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Token OAuth2 da conta de serviço para a Google Play Developer API (fluxo JWT bearer do
 * Google). O JWT é assinado com a chave privada do JSON da conta de serviço (RS256) e trocado
 * por um access token, guardado em cache até perto de expirar.
 */
@Component
public class GooglePlayAccessTokenProvider {

    private static final String SCOPE = "https://www.googleapis.com/auth/androidpublisher";
    private static final String DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";

    private final GooglePlayConfig config;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    private String cachedToken;
    private Instant cachedUntil = Instant.EPOCH;

    public GooglePlayAccessTokenProvider(GooglePlayConfig config, ObjectMapper objectMapper,
                                         RestClient.Builder builder) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.restClient = builder.build();
    }

    public synchronized String accessToken() {
        if (cachedToken != null && Instant.now().isBefore(cachedUntil)) {
            return cachedToken;
        }
        try {
            JsonNode account = objectMapper.readTree(serviceAccountJson());
            String tokenUri = account.path("token_uri").asText(DEFAULT_TOKEN_URI);
            Instant now = Instant.now();
            String assertion = Jwts.builder()
                .issuer(account.path("client_email").asText())
                .audience().add(tokenUri).and()
                .claim("scope", SCOPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(privateKey(account.path("private_key").asText()), Jwts.SIG.RS256)
                .compact();

            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
            form.add("assertion", assertion);
            JsonNode response = restClient.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);

            cachedToken = response.path("access_token").asText();
            long expiresIn = response.path("expires_in").asLong(3600);
            cachedUntil = now.plusSeconds(Math.max(60, expiresIn - 120));
            return cachedToken;
        } catch (Exception e) {
            // Sem detalhes da chave no log: só o tipo do erro.
            throw new GooglePlayApiException("Falha ao autenticar a conta de serviço do Google Play: "
                + e.getClass().getSimpleName(), e);
        }
    }

    /** Aceita o JSON da conta de serviço em texto puro ou em base64 (mais fácil de pôr no .env). */
    private String serviceAccountJson() {
        String raw = config.getServiceAccountJson().trim();
        if (raw.startsWith("{")) {
            return raw;
        }
        return new String(Base64.getDecoder().decode(raw), StandardCharsets.UTF_8);
    }

    private static PrivateKey privateKey(String pem) throws Exception {
        String base64 = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(base64);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }
}
