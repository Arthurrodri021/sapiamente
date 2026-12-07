package com.platform.modules.admin.observability;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.modules.admin.dto.AdminDashboardDtos.LogLine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Cliente mínimo do {@code /loki/api/v1/query_range} do Loki para o stream de logs recentes.
 *
 * Graceful degradation idêntico ao {@link PrometheusQueryClient}: desativado/fora do ar => lista vazia.
 */
@Component
public class LokiQueryClient {

    private static final Logger log = LoggerFactory.getLogger(LokiQueryClient.class);

    private final ObservabilityConfig config;
    private final RestClient http = RestClient.builder().build();

    public LokiQueryClient(ObservabilityConfig config) {
        this.config = config;
    }

    public boolean isEnabled() {
        return config.lokiEnabled();
    }

    /**
     * Últimas {@code limit} linhas do stream {@code logql} (ex.: {@code {application="platform-backend"}}),
     * mais recentes primeiro. Em falha devolve lista vazia — nunca lança.
     */
    public List<LogLine> recentLogs(String logql, int limit) {
        if (!isEnabled()) {
            return List.of();
        }
        Instant now = Instant.now();
        long endNs = now.getEpochSecond() * 1_000_000_000L;
        long startNs = now.minus(30, ChronoUnit.MINUTES).getEpochSecond() * 1_000_000_000L;
        try {
            URI uri = UriComponentsBuilder.fromHttpUrl(config.getLokiUrl())
                .path("/loki/api/v1/query_range")
                .queryParam("query", logql)
                .queryParam("limit", limit)
                .queryParam("start", startNs)
                .queryParam("end", endNs)
                .queryParam("direction", "backward")
                .build()
                .toUri();

            JsonNode resp = http.get().uri(uri).retrieve().body(JsonNode.class);
            return parse(resp, limit);
        } catch (Exception e) {
            log.debug("Loki indisponível em {}: {}", config.getLokiUrl(), e.getMessage());
            return List.of();
        }
    }

    private List<LogLine> parse(JsonNode resp, int limit) {
        if (resp == null || !"success".equals(resp.path("status").asText())) {
            return List.of();
        }
        JsonNode streams = resp.path("data").path("result");
        if (!streams.isArray() || streams.isEmpty()) {
            return List.of();
        }
        List<LogLine> out = new ArrayList<>();
        for (JsonNode stream : streams) {
            for (JsonNode entry : stream.path("values")) { // [ "<nanoTs>", "<linha>" ]
                if (entry.isArray() && entry.size() == 2) {
                    long ns = Long.parseLong(entry.get(0).asText());
                    String line = entry.get(1).asText();
                    out.add(new LogLine(Instant.ofEpochMilli(ns / 1_000_000L).toString(), line));
                }
            }
        }
        // mais recentes primeiro; corta no limite
        out.sort(Comparator.comparing(LogLine::time).reversed());
        return out.size() > limit ? out.subList(0, limit) : out;
    }
}
