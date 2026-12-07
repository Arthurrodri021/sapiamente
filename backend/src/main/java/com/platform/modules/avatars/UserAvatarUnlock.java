package com.platform.modules.avatars;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Ícone (avatar de template) desbloqueado por um usuário. Ver V93. */
@Entity
@Table(name = "user_avatar_unlocks",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "avatar_id"}))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAvatarUnlock {

    public static final String SOURCE_DAILY_REWARD = "DAILY_REWARD";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "avatar_id", nullable = false, length = 60)
    private String avatarId;

    @Column(nullable = false, length = 30)
    private String source;

    @Column(name = "unlocked_at", nullable = false)
    @Builder.Default
    private Instant unlockedAt = Instant.now();
}
