package com.platform.shared.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_achievements")
@Getter @Setter @NoArgsConstructor
public class UserAchievement {

    @EmbeddedId
    private Id id;

    @Column(name = "unlocked_at", nullable = false)
    private Instant unlockedAt;

    @Embeddable
    @Getter @Setter @NoArgsConstructor
    public static class Id implements Serializable {
        @Column(name = "user_id") private UUID userId;
        @Column(name = "achievement_id") private Integer achievementId;
    }
}
