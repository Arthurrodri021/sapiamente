package com.platform.modules.push.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Token de push (FCM/APNs) de um dispositivo do usuário — registrado pelo app mobile para
 * notificações de streak/metas. O {@code token} é único: se o mesmo aparelho relogar com outra
 * conta, a linha migra para o novo {@code userId} (upsert por token). Uma linha por token.
 */
@Entity
@Table(name = "push_tokens")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PushToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "push_token_id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String token;

    /** ANDROID | IOS | WEB. */
    @Column(nullable = false)
    private String platform;

    @Column(name = "device_id")
    private String deviceId;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_seen_at", nullable = false)
    @Builder.Default
    private Instant lastSeenAt = Instant.now();
}
