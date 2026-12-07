package com.platform.modules.league.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Alocação de um usuário numa SALA (coorte) das Ligas em uma semana específica.
 * Chave natural composta (user_id, cycle): uma linha por usuário por semana. O {@code cohort} numera
 * as salas dentro de um mesmo {@code (tier, cycle)} (0-based). Os usuários são empacotados em salas de
 * ~{@code gamification.league.cohort_size} na ordem em que ganham o primeiro XP da semana.
 */
@Entity
@Table(name = "league_placements")
@IdClass(LeaguePlacement.Key.class)
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaguePlacement {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    /** Semana ISO (AAAA-Www). */
    @Id
    @Column(name = "cycle", length = 20)
    private String cycle;

    /** Divisão (0=Bronze .. 5=Diamante) da sala nesta semana. */
    @Column(nullable = false)
    private int tier;

    /** Número da sala dentro do (tier, cycle), 0-based. */
    @Column(nullable = false)
    private int cohort;

    @CreationTimestamp
    @Column(name = "placed_at", nullable = false)
    private Instant placedAt;

    /** Chave composta (user_id, cycle). */
    @Getter @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private UUID userId;
        private String cycle;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(userId, key.userId) && Objects.equals(cycle, key.cycle);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, cycle);
        }
    }
}
