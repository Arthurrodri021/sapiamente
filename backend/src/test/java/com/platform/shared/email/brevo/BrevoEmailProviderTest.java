package com.platform.shared.email.brevo;

import com.platform.config.EmailConfig;
import com.platform.shared.email.brevo.dto.BrevoEmailRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrevoEmailProviderTest {

    @Mock BrevoApi brevoApi;

    private BrevoEmailProvider provider;

    @BeforeEach
    void setUp() {
        EmailConfig config = new EmailConfig();
        config.setFrom("no-reply@answer.app");
        config.setFromName("Sapiamente");
        config.setAppBaseUrl("https://app.answer.com");
        provider = new BrevoEmailProvider(brevoApi, config);
    }

    private BrevoEmailRequest captureSend() {
        ArgumentCaptor<BrevoEmailRequest> captor = ArgumentCaptor.forClass(BrevoEmailRequest.class);
        verify(brevoApi).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void sendsPasswordResetWithSenderRecipientAndLink() {
        provider.sendPasswordReset("ana@example.com", "tok-123");

        BrevoEmailRequest req = captureSend();
        assertThat(req.sender().name()).isEqualTo("Sapiamente");
        assertThat(req.sender().email()).isEqualTo("no-reply@answer.app");
        assertThat(req.to()).singleElement().satisfies(r -> assertThat(r.email()).isEqualTo("ana@example.com"));
        assertThat(req.subject()).isEqualTo("Redefinição de senha");
        assertThat(req.htmlContent())
            .contains("https://app.answer.com/auth/reset-password?token=tok-123");
    }

    @Test
    void sendsEmailConfirmationWithAppBaseUrlLink() {
        provider.sendEmailConfirmation("ana@example.com", "confirm-tok");

        assertThat(captureSend().htmlContent())
            .contains("https://app.answer.com/auth/confirm-email?token=confirm-tok");
    }

    @Test
    void sendsEmailChangeVerificationToTheNewAddress() {
        provider.sendEmailChangeVerification("novo@example.com", "chg-tok");

        BrevoEmailRequest req = captureSend();
        assertThat(req.to()).singleElement().satisfies(r -> assertThat(r.email()).isEqualTo("novo@example.com"));
        assertThat(req.htmlContent())
            .contains("https://app.answer.com/auth/confirm-email-change?token=chg-tok");
    }

    @Test
    void escapesDynamicValuesInBody() {
        provider.sendWelcome("ana@example.com", "<script>x</script>");

        assertThat(captureSend().htmlContent())
            .doesNotContain("<script>x</script>")
            .contains("&lt;script&gt;");
    }

    @Test
    void sendsProgressDigestWithStatsAndDashboardLink() {
        provider.sendProgressDigest("ana@example.com", "Ana", "na última semana", 4, 72.5, 5400);

        BrevoEmailRequest req = captureSend();
        assertThat(req.subject()).isEqualTo("Seu resumo de evolução — na última semana");
        assertThat(req.htmlContent())
            .contains("4</strong>")
            .contains("73%</strong>")
            .contains("1h 30min</strong>")
            .contains("https://app.answer.com/dashboard");
    }

    @Test
    void swallowsApiFailureSoAuthFlowsAreNotBroken() {
        doThrow(new RuntimeException("brevo down")).when(brevoApi).send(org.mockito.ArgumentMatchers.any());

        assertThatCode(() -> provider.sendPasswordReset("ana@example.com", "tok"))
            .doesNotThrowAnyException();
    }
}
