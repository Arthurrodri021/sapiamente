package com.platform.modules.league.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Divisão atual de um usuário nas Ligas (uma linha por usuário; PK = user_id).
 * {@code lastResult}/{@code lastResultCycle} guardam o desfecho do último fechamento semanal
 * (para a UI mostrar o banner "você subiu/desceu" uma vez).
 */
@Entity
@Table(name = "league_memberships")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeagueMembership {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    /** Índice da divisão (0=Bronze .. 5=Diamante). Ver {@link com.platform.modules.league.LeagueTier}. */
    @Column(nullable = false)
    @Builder.Default
    private int tier = 0;

    @Column(name = "last_result")
    private String lastResult;

    @Column(name = "last_result_cycle")
    private String lastResultCycle;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
