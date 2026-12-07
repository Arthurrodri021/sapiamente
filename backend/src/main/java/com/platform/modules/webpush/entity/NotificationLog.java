package com.platform.modules.webpush.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Registro de notificação enviada — garante que a mesma notificação ({@code type} + {@code dedupKey})
 * nunca seja enviada duas vezes ao mesmo usuário (UNIQUE(user_id, type, dedup_key)).
 */
@Entity
@Table(name = "notification_log",
    uniqueConstraints = @UniqueConstraint(name = "uq_notification_log", columnNames = {"user_id", "type", "dedup_key"}))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(name = "dedup_key", nullable = false, length = 150)
    private String dedupKey;

    @Column(name = "sent_at", nullable = false)
    @Builder.Default
    private Instant sentAt = Instant.now();
}
