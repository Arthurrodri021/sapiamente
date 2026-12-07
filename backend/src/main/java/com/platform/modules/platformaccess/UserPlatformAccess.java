package com.platform.modules.platformaccess;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Uso de uma plataforma por um usuário: primeira e última vez (painel admin). */
@Entity
@Table(name = "user_platform_access",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "platform"}))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPlatformAccess {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClientPlatform platform;

    @Column(name = "first_seen_at", nullable = false)
    @Builder.Default
    private Instant firstSeenAt = Instant.now();

    @Column(name = "last_seen_at", nullable = false)
    @Builder.Default
    private Instant lastSeenAt = Instant.now();
}
