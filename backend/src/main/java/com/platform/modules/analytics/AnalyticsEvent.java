package com.platform.modules.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Evento de uso (Camada 2 da Inteligência): tela vista, paywall, planos, checkout, saída do simulado.
 * {@code userId} vem do token (nunca do cliente); {@code anonymousId} liga visitas antes do login.
 */
@Entity
@Table(name = "analytics_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "anonymous_id", length = 64)
    private String anonymousId;

    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "event", nullable = false, length = 40)
    private String event;

    @Column(name = "path", length = 200)
    private String path;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "properties")
    private Map<String, Object> properties;

    @Column(name = "platform", nullable = false, length = 20)
    private String platform;

    /** País do cliente (ISO alpha-2, via CF-IPCountry). Null = desconhecido. */
    @Column(name = "country", length = 2)
    private String country;

    @Column(name = "client_at")
    private Instant clientAt;

    @Builder.Default
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
