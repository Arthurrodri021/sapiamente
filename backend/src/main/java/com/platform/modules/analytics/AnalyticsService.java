package com.platform.modules.analytics;

import com.platform.modules.analytics.dto.TrackEventsRequest;
import com.platform.modules.platformaccess.ClientPlatform;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Recebe os lotes de eventos de uso (Camada 2 da Inteligência) e aplica a retenção.
 * Tudo o que não está no catálogo é descartado; o usuário vem do token, nunca do corpo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    static final int MIN_RETENTION_DAYS = 30;
    private static final int DEFAULT_RETENTION_DAYS = 365;
    private static final Pattern CLIENT_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
    /** Relógio do cliente fora desta janela é ignorado (fica só o horário do servidor). */
    private static final Duration CLIENT_CLOCK_SKEW = Duration.ofDays(1);

    private final AnalyticsEventRepository repository;
    private final UserRepository userRepository;
    private final SettingsService settings;

    /**
     * Grava os eventos válidos do lote e devolve quantos foram aceitos.
     *
     * @param email     usuário autenticado (null = visitante)
     * @param platform  cabeçalho {@code X-Client-Platform} do app (null no site)
     * @param userAgent para classificar o site em celular/computador
     * @param country   país do cliente (ISO alpha-2, já normalizado) ou null
     */
    @Transactional
    public int track(TrackEventsRequest request, String email, String platform, String userAgent, String country) {
        if (request == null || request.events() == null || request.events().isEmpty()) return 0;
        UUID userId = email == null ? null : userRepository.findByEmail(email).map(User::getId).orElse(null);
        String anonymousId = clientId(request.anonymousId());
        String sessionId = clientId(request.sessionId());
        if (userId == null && anonymousId == null) return 0; // evento sem dono não serve para nenhuma análise
        String plat = ClientPlatform.detect(platform, userAgent).name();
        Instant now = Instant.now();

        List<AnalyticsEvent> toSave = new ArrayList<>();
        for (TrackEventsRequest.Event e : request.events()) {
            if (e == null || !AnalyticsEventCatalog.isKnown(e.name())) continue;
            String path = AnalyticsEventCatalog.normalizePath(e.path());
            // Tela do admin (ou caminho inválido) não entra como page_view.
            if (AnalyticsEventCatalog.PAGE_VIEW.equals(e.name()) && path == null) continue;
            Map<String, Object> props = AnalyticsEventCatalog.sanitizeProperties(e.name(), e.props());
            toSave.add(AnalyticsEvent.builder()
                .userId(userId)
                .anonymousId(anonymousId)
                .sessionId(sessionId)
                .event(e.name())
                .path(path)
                .properties(props)
                .platform(plat)
                .country(country)
                .clientAt(clientTime(e.at(), now))
                .createdAt(now)
                .build());
        }
        if (!toSave.isEmpty()) repository.saveAll(toSave);
        return toSave.size();
    }

    /** Apaga eventos mais velhos que a retenção configurada (mínimo de {@value #MIN_RETENTION_DAYS} dias). */
    @Transactional
    public int purgeExpired() {
        int days = Math.max(MIN_RETENTION_DAYS, settings.getInt(SettingKeys.ANALYTICS_RETENTION_DAYS, DEFAULT_RETENTION_DAYS));
        int deleted = repository.deleteOlderThan(Instant.now().minus(Duration.ofDays(days)));
        if (deleted > 0) log.info("event=analytics_events_purged count={} retentionDays={}", deleted, days);
        return deleted;
    }

    private static String clientId(String raw) {
        return raw != null && CLIENT_ID.matcher(raw).matches() ? raw : null;
    }

    private static Instant clientTime(Instant at, Instant now) {
        if (at == null) return null;
        return Duration.between(at, now).abs().compareTo(CLIENT_CLOCK_SKEW) > 0 ? null : at;
    }
}
