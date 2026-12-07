package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Configuração do Google Play Billing (assinatura Premium no app Android).
 * serviceAccountJson em branco => integração desativada (verificação de compra indisponível).
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.google-play")
public class GooglePlayConfig {
    /** Pacote do app no Play (applicationId). */
    private String packageName = "com.sapiamente.sapiamente_app";
    /** JSON da conta de serviço (texto puro ou em base64). NUNCA deve ser logado. */
    private String serviceAccountJson = "";
    /** Segredo enviado pelo Pub/Sub na URL de push (?token=...) das notificações em tempo real. */
    private String rtdnToken = "";
    private String apiBaseUrl = "https://androidpublisher.googleapis.com/androidpublisher/v3";

    public boolean isEnabled() {
        return StringUtils.hasText(serviceAccountJson);
    }
}
