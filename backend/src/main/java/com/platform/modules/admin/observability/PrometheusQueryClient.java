package com.platform.modules.admin.observability;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.modules.admin.dto.AdminDashboardDtos.TimePoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Cliente mínimo do endpoint {@code /api/v1/query_range} do Prometheus.
 *
 * Graceful degradation: desativado (URL vazia) ou Prometheus fora do ar => devolve lista vazia,
 * e o Dashboard admin marca as séries como indisponíveis (comportamento idêntico ao atual).
 */
@Component
public class PrometheusQueryClient {

    private static final Logger log = LoggerFactory.getLogger(PrometheusQueryClient.class);

    private final ObservabilityConfig config;
    private final RestClient http = RestClient.builder().build();

    public PrometheusQueryClient(ObservabilityConfig config) {
        this.config = config;
    }

    public boolean isEnabled() {
        return config.prometheusEnabled();
    }

    /**
     * Executa um range query e devolve a PRIMEIRA série como pontos (epochSeconds, value).
     * Em falha (desativado, timeout, erro do Prometheus) devolve lista vazia — nunca lança.
     */
    public List<TimePoint> queryRange(String promql, int rangeMinutes, int stepSeconds) {
        if (!isEnabled()) {
            return List.of();
        }
        long end = Instant.now().getEpochSecond();
        long start = end - (long) rangeMinutes * 60;
        try {
            URI uri = UriComponentsBuilder.fromHttpUrl(config.getPrometheusUrl())
                .path("/api/v1/query_range")
                .queryParam("query", promql)
                .queryParam("start", start)
                .queryParam("end", end)
                .queryParam("step", stepSeconds + "s")
                .build()
                .toUri();

            JsonNode resp = http.get().uri(uri).retrieve().body(JsonNode.class);
            return parse(resp);
        } catch (Exception e) {
            log.debug("Prometheus indisponível em {}: {}", config.getPrometheusUrl(), e.getMessage());
            return List.of();
        }
    }

    private List<TimePoint> parse(JsonNode resp) {
        if (resp == null || !"success".equals(resp.path("status").asText())) {
            return List.of();
        }
        JsonNode result = resp.path("data").path("result");
        if (!result.isArray() || result.isEmpty()) {
            return List.of();
        }
        JsonNode values = result.get(0).path("values"); // matrix: [[ts, "val"], ...]
        List<TimePoint> out = new ArrayList<>();
        for (JsonNode v : values) {
            if (v.isArray() && v.size() == 2) {
                long ts = v.get(0).asLong();
                double val = v.get(1).asDouble();
                out.add(new TimePoint(ts, Math.round(val * 100.0) / 100.0));
            }
        }
        return out;
    }
}
