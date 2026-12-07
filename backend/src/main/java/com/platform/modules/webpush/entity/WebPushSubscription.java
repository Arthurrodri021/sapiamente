package com.platform.modules.webpush.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Assinatura de push de um navegador (o {@code PushSubscription} do Service Worker). O
 * {@code endpoint} é único: se o mesmo navegador assinar logado com outra conta, a linha migra
 * para o novo {@code userId} (upsert por endpoint). Apagada quando o push service responde 404/410.
 */
@Entity
@Table(name = "web_push_subscriptions")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebPushSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** URL do push service (FCM, Mozilla, Apple, WNS). */
    @Column(nullable = false, unique = true, length = 2048)
    private String endpoint;

    /** Chave pública ECDH P-256 do navegador (base64url). */
    @Column(nullable = false, length = 200)
    private String p256dh;

    /** Segredo de autenticação do navegador (base64url). */
    @Column(nullable = false, length = 100)
    private String auth;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** Último envio aceito pelo push service. */
    @Column(name = "last_used_at")
    private Instant lastUsedAt;
}
