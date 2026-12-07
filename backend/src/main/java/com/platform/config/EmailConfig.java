package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração do e-mail transacional (Brevo).
 * brevoApiKey em branco => BrevoEmailProvider desativado (MockEmailProvider permanece ativo em dev/test).
 * Preencha BREVO_API_KEY (dev ou prod) para enviar e-mails de verdade.
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.email")
public class EmailConfig {
    /** Chave de API do Brevo. NUNCA deve ser logada. Em branco => Mock. */
    private String brevoApiKey = "";
    private String brevoBaseUrl = "https://api.brevo.com/v3";
    /** Remetente verificado no Brevo (ex.: no-reply@seudominio.com). */
    private String from = "no-reply@sapiamente.local";
    private String fromName = "Sapiamente";
    /** Base usada para montar os links dos e-mails (confirmação, reset). */
    private String appBaseUrl = "http://localhost:4200";
}
