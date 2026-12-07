package com.platform.modules.analytics.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Lote de eventos de uso enviado pelo site/app. O usuário NÃO vem aqui: o backend usa o token.
 * Campos fora do catálogo são descartados no serviço (ver {@code AnalyticsEventCatalog}).
 */
public record TrackEventsRequest(
    @Size(max = 64) String anonymousId,
    @Size(max = 64) String sessionId,
    @NotNull @Size(max = 50) List<@Valid Event> events
) {
    public record Event(
        @NotNull @Size(max = 40) String name,
        @Size(max = 300) String path,
        @Size(max = 15) Map<String, Object> props,
        Instant at
    ) {}
}
