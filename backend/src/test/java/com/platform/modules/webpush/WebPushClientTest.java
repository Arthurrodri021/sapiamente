package com.platform.modules.webpush;

import com.platform.config.WebPushConfig;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;

import static org.assertj.core.api.Assertions.assertThat;

class WebPushClientTest {

    @Test
    void withoutKeys_isDisabledAndHasNoPublicKey() {
        WebPushClient client = new WebPushClient(new WebPushConfig());

        assertThat(client.isEnabled()).isFalse();
        assertThat(client.publicKey()).isEmpty();
    }

    @Test
    void withInvalidKeys_isDisabledInsteadOfFailingBoot() {
        WebPushConfig config = new WebPushConfig();
        config.setPublicKey("nao-e-uma-chave");
        config.setPrivateKey("tambem-nao");

        assertThat(new WebPushClient(config).isEnabled()).isFalse();
    }

    @Test
    void withValidKeys_isEnabled() {
        WebPushClient client = new WebPushClient(validConfig());

        assertThat(client.isEnabled()).isTrue();
        assertThat(client.publicKey()).isNotBlank();
    }

    @Test
    void isAllowedEndpoint_acceptsOnlyKnownHttpsPushServices() {
        WebPushClient client = new WebPushClient(validConfig());

        assertThat(client.isAllowedEndpoint("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(client.isAllowedEndpoint("https://updates.push.services.mozilla.com/wpush/v2/x")).isTrue();
        assertThat(client.isAllowedEndpoint("https://web.push.apple.com/QGx")).isTrue();
        assertThat(client.isAllowedEndpoint("https://db5p.notify.windows.com/w/?token=x")).isTrue();

        assertThat(client.isAllowedEndpoint("http://fcm.googleapis.com/fcm/send/abc")).isFalse();   // sem TLS
        assertThat(client.isAllowedEndpoint("https://evil.com/fcm.googleapis.com")).isFalse();
        assertThat(client.isAllowedEndpoint("https://fcm.googleapis.com.evil.com/x")).isFalse();
        assertThat(client.isAllowedEndpoint("https://localhost:8080/actuator")).isFalse();      // SSRF
        assertThat(client.isAllowedEndpoint("::not a uri::")).isFalse();
    }

    static WebPushConfig validConfig() {
        KeyPair pair = WebPushCrypto.generateKeyPair();
        WebPushConfig config = new WebPushConfig();
        config.setPublicKey(WebPushCrypto.b64url(WebPushCrypto.encodePublicKey((ECPublicKey) pair.getPublic())));
        config.setPrivateKey(WebPushCrypto.b64url(WebPushCrypto.encodePrivateKey((ECPrivateKey) pair.getPrivate())));
        return config;
    }
}
