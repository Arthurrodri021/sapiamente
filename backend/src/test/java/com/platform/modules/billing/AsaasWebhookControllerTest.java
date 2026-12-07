package com.platform.modules.billing;

import com.platform.shared.exception.GlobalExceptionHandler;
import com.platform.shared.payment.asaas.AsaasWebhookTranslator;
import com.platform.shared.payment.dto.WebhookPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste HTTP (MockMvc standalone) do webhook nativo do Asaas: verificação de token compartilhado,
 * delegação ao BillingService e códigos de resposta — inclusive o 405 no GET (endpoint POST-only,
 * caso de abrir a URL no navegador). Usa o WebhookSignatureVerifier real com um segredo conhecido.
 */
@ExtendWith(MockitoExtension.class)
class AsaasWebhookControllerTest {

    private static final String SECRET = "s3cr3t-webhook";
    private static final String PATH = "/api/billing/webhook/asaas";

    @Mock BillingService billingService;
    @Mock AsaasWebhookTranslator translator;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AsaasWebhookController controller = new AsaasWebhookController(
            billingService,
            new WebhookSignatureVerifier(SECRET, new org.springframework.mock.env.MockEnvironment()),
            translator);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void post_withValidToken_returns200_andHandlesTranslatedPayload() throws Exception {
        WebhookPayload payload = new WebhookPayload(
            "PAYMENT_CONFIRMED", "pay_1", "CONFIRMED", "user-1", "premium-monthly", null);
        when(translator.translate(any())).thenReturn(Optional.of(payload));

        mockMvc.perform(post(PATH)
                .header("asaas-access-token", SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event\":\"PAYMENT_CONFIRMED\",\"payment\":{}}"))
            .andExpect(status().isOk());

        verify(billingService).handleWebhook(payload);
    }

    @Test
    void post_withInvalidToken_returns401_andDoesNotProcess() throws Exception {
        mockMvc.perform(post(PATH)
                .header("asaas-access-token", "token-errado")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event\":\"PAYMENT_CONFIRMED\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(billingService, translator);
    }

    @Test
    void post_unmappedEvent_returns200_withoutHandling() throws Exception {
        when(translator.translate(any())).thenReturn(Optional.empty());

        mockMvc.perform(post(PATH)
                .header("asaas-access-token", SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event\":\"PAYMENT_CREATED\"}"))
            .andExpect(status().isOk());

        verifyNoInteractions(billingService);
    }

    @Test
    void get_isMethodNotAllowed_405_notServerError() throws Exception {
        // Abrir a URL no navegador (GET) num endpoint POST-only deve dar 405, não 500.
        mockMvc.perform(get(PATH))
            .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(billingService, translator);
    }
}
