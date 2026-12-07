package com.platform.modules.powerup.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Nível de uma trilha específica para um usuário (progressão independente por trilha/matéria). */
@Entity
@Table(name = "user_trilha_levels")
@IdClass(UserTrilhaLevel.Id.class)
@Getter @Setter @NoArgsConstructor
public class UserTrilhaLevel {

    @jakarta.persistence.Id
    @Column(name = "user_id")
    private UUID userId;

    @jakarta.persistence.Id
    @Column(name = "trilha_key")
    private String trilhaKey;

    @Column(name = "level", nullable = false)
    private int level = 1;

    @Column(name = "correct_count", nullable = false)
    private int correctCount = 0;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public UserTrilhaLevel(UUID userId, String trilhaKey) {
        this.userId = userId;
        this.trilhaKey = trilhaKey;
    }

    @Getter @Setter @NoArgsConstructor
    public static class Id implements Serializable {
        private UUID userId;
        private String trilhaKey;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id id)) return false;
            return java.util.Objects.equals(userId, id.userId)
                && java.util.Objects.equals(trilhaKey, id.trilhaKey);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(userId, trilhaKey);
        }
    }
}
