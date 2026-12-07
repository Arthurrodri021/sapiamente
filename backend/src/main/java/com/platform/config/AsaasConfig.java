package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração do gateway Asaas.
 * apiKey em branco => integração desativada (MockPaymentProvider permanece como bean ativo).
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.asaas")
public class AsaasConfig {
    /** Chave de API (sandbox ou produção). NUNCA deve ser logada. */
    private String apiKey = "";
    private String baseUrl = "https://api-sandbox.asaas.com/v3";
    private String successUrl = "http://localhost:4200/planos?checkout=success";
}
