package com.platform.modules.analytics;

import com.platform.modules.analytics.dto.TrackEventsRequest;
import com.platform.modules.analytics.dto.TrackEventsRequest.Event;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final String ANON = "3f1c2b7a-9d4e-4a1b-8c2d-123456789abc";

    @Mock AnalyticsEventRepository repository;
    @Mock UserRepository userRepository;
    @Mock SettingsService settings;

    @InjectMocks AnalyticsService service;

    @Test
    @SuppressWarnings("unchecked")
    void tracksOnlyCatalogEventsLinkedToTheTokenUserWithSanitizedData() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        Instant now = Instant.now();

        var req = new TrackEventsRequest(ANON, "sessao-1234", List.of(
            new Event("page_view", "/simulados/execucao/3f1c2b7a-9d4e-4a1b-8c2d-123456789abc?x=1", null, now),
            new Event("plans_viewed", "/planos", Map.of("from", "score_locked", "email", "ana@x.com"), now),
            new Event("paywall_shown", null, Map.of("reason", "texto livre com espaço"), now.minus(Duration.ofDays(3))),
            new Event("page_view", "/admin/usuarios", null, now),
            new Event("hack_event", "/x", Map.of("a", "b"), now)));

        int accepted = service.track(req, "ana@x.com", null, "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0)", "BR");

        assertThat(accepted).isEqualTo(3);
        ArgumentCaptor<List<AnalyticsEvent>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<AnalyticsEvent> saved = captor.getValue();
        assertThat(saved).extracting(AnalyticsEvent::getEvent).containsExactly("page_view", "plans_viewed", "paywall_shown");
        assertThat(saved).allSatisfy(e -> {
            assertThat(e.getUserId()).isEqualTo(userId);
            assertThat(e.getAnonymousId()).isEqualTo(ANON);
            assertThat(e.getPlatform()).isEqualTo("WEB_MOBILE");
            assertThat(e.getCountry()).isEqualTo("BR");
        });
        assertThat(saved.get(0).getPath()).isEqualTo("/simulados/execucao/:id");
        assertThat(saved.get(1).getProperties()).containsExactly(Map.entry("from", "score_locked"));
        // Texto livre não passa; relógio do cliente muito fora do servidor é descartado.
        assertThat(saved.get(2).getProperties()).isNull();
        assertThat(saved.get(2).getClientAt()).isNull();
    }

    @Test
    void visitorWithoutAnonymousIdIsIgnoredAndAppHeaderWins() {
        assertThat(service.track(new TrackEventsRequest("x", null,
            List.of(new Event("page_view", "/", null, null))), null, null, "Mozilla", null)).isZero();
        verify(repository, never()).saveAll(any());

        int accepted = service.track(new TrackEventsRequest(ANON, null,
            List.of(new Event("app_open", null, Map.of("version", "1.0.10"), null))), null, "APP", "Dart/3.0 (dart:io)", null);
        assertThat(accepted).isEqualTo(1);
    }

    @Test
    void purgeNeverKeepsLessThanThirtyDays() {
        when(settings.getInt(eq(SettingKeys.ANALYTICS_RETENTION_DAYS), anyInt())).thenReturn(5);
        when(repository.deleteOlderThan(any())).thenReturn(7);

        assertThat(service.purgeExpired()).isEqualTo(7);

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteOlderThan(cutoff.capture());
        long days = Duration.between(cutoff.getValue(), Instant.now()).toDays();
        assertThat(days).isBetween(29L, 30L);
    }

    @Test
    void catalogNormalizesPathsAndKeepsOnlyShortValues() {
        assertThat(AnalyticsEventCatalog.normalizePath("/blog/guia-enem-2026")).isEqualTo("/blog/guia-enem-2026");
        assertThat(AnalyticsEventCatalog.normalizePath("/")).isEqualTo("/");
        assertThat(AnalyticsEventCatalog.normalizePath("/simulados/123/revisao")).isEqualTo("/simulados/:id/revisao");
        assertThat(AnalyticsEventCatalog.normalizePath("/admin")).isNull();
        assertThat(AnalyticsEventCatalog.normalizePath("javascript:alert(1)")).isNull();
        assertThat(AnalyticsEventCatalog.normalizePath("/a b")).isNull();

        assertThat(AnalyticsEventCatalog.sanitizeProperties("simulado_exit",
            Map.of("reason", "pause", "answered", 12, "total", 999_999, "extra", "x")))
            .containsOnly(Map.entry("reason", "pause"), Map.entry("answered", 12L));
        assertThat(AnalyticsEventCatalog.sanitizeProperties("checkout_started", Map.of("coupon", true)))
            .containsExactly(Map.entry("coupon", true));
    }
}
