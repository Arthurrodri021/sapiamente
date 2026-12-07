package com.platform.modules.admin.observability;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * URLs da stack de observabilidade consumida pelo Dashboard admin (séries e logs).
 *
 * Em branco => o dashboard cai no modo Micrometer-só (séries/logs marcados como indisponíveis),
 * espelhando o padrão no-op de Asaas/Brevo/R2. Preencha {@code PROMETHEUS_URL}/{@code LOKI_URL}
 * (local: a stack de {@code docker-compose.observability.yml}) para acender as séries e o stream de logs.
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.observability")
public class ObservabilityConfig {

    /** Base do Prometheus (ex.: http://localhost:9090). Vazio => séries históricas desativadas. */
    private String prometheusUrl = "";

    /** Base do Loki (ex.: http://localhost:3100). Vazio => logs ao vivo desativados. */
    private String lokiUrl = "";

    public boolean prometheusEnabled() {
        return prometheusUrl != null && !prometheusUrl.isBlank();
    }

    public boolean lokiEnabled() {
        return lokiUrl != null && !lokiUrl.isBlank();
    }
}
