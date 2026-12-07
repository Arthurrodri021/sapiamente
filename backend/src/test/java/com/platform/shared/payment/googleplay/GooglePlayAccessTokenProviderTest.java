package com.platform.shared.payment.googleplay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.config.GooglePlayConfig;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GooglePlayAccessTokenProviderTest {

    @Test
    void signsJwtWithServiceAccountKey_exchangesForToken_andCachesIt() throws Exception {
        KeyPair keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
            + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
            + "\n-----END PRIVATE KEY-----\n";
        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.createObjectNode()
            .put("client_email", "play@projeto.iam.gserviceaccount.com")
            .put("private_key", pem)
            .put("token_uri", "https://oauth2.googleapis.com/token")
            .toString();

        GooglePlayConfig config = new GooglePlayConfig();
        // Em base64, como fica no .env da VPS.
        config.setServiceAccountJson(Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AtomicReference<String> body = new AtomicReference<>();
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
            .andExpect(method(org.springframework.http.HttpMethod.POST))
            .andExpect(request -> body.set(request.getBody().toString()))
            .andRespond(withSuccess("{\"access_token\":\"ya29.abc\",\"expires_in\":3599}", MediaType.APPLICATION_JSON));

        GooglePlayAccessTokenProvider provider = new GooglePlayAccessTokenProvider(config, mapper, builder);

        assertThat(provider.accessToken()).isEqualTo("ya29.abc");
        assertThat(provider.accessToken()).isEqualTo("ya29.abc"); // do cache: uma chamada só
        server.verify();

        String form = URLDecoder.decode(body.get(), StandardCharsets.UTF_8);
        assertThat(form).contains("grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer");
        String assertion = form.substring(form.indexOf("assertion=") + "assertion=".length()).split("&")[0];
        Claims claims = Jwts.parser().verifyWith(keys.getPublic()).build().parseSignedClaims(assertion).getPayload();
        assertThat(claims.getIssuer()).isEqualTo("play@projeto.iam.gserviceaccount.com");
        assertThat(claims.getAudience()).containsExactly("https://oauth2.googleapis.com/token");
        assertThat(claims.get("scope")).isEqualTo("https://www.googleapis.com/auth/androidpublisher");
    }
}
