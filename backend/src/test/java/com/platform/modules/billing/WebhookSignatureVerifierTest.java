package com.platform.modules.billing;

import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookSignatureVerifierTest {

    /** Ambiente sem perfil ativo (não-prod) — verificação é ignorada sem segredo. */
    private static WebhookSignatureVerifier verifier(String secret) {
        return new WebhookSignatureVerifier(secret, new MockEnvironment());
    }

    @Test
    void verify_withoutConfiguredSecret_isSkipped() {
        WebhookSignatureVerifier verifier = verifier("");

        assertThatCode(() -> verifier.verify(null)).doesNotThrowAnyException();
        assertThatCode(() -> verifier.verify("qualquer-coisa")).doesNotThrowAnyException();
    }

    @Test
    void verify_inProdWithoutSecret_failsClosed() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier("", prod);

        assertThatThrownBy(() -> verifier.verify("qualquer-coisa"))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> org.assertj.core.api.Assertions.assertThat(((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void verify_validToken_passes() {
        WebhookSignatureVerifier verifier = verifier("segredo-webhook");

        assertThatCode(() -> verifier.verify("segredo-webhook")).doesNotThrowAnyException();
    }

    @Test
    void verify_invalidToken_isUnauthorized() {
        WebhookSignatureVerifier verifier = verifier("segredo-webhook");

        assertThatThrownBy(() -> verifier.verify("token-errado"))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> org.assertj.core.api.Assertions.assertThat(((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void verify_missingToken_isUnauthorized() {
        WebhookSignatureVerifier verifier = verifier("segredo-webhook");

        assertThatThrownBy(() -> verifier.verify(null))
            .isInstanceOf(BusinessException.class);
    }
}
