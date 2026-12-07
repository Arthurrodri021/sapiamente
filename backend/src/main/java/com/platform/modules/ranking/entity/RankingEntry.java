package com.platform.modules.ranking.entity;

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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Entrada de ranking (fundação de gamificação): a pontuação de um usuário num {@code board}
 * (dinâmica) e {@code cycle} (janela dia/semana/mês). Única por (board, cycle, user).
 */
@Entity
@Table(name = "ranking_entries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RankingEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "ranking_entry_id")
    private UUID id;

    @Column(nullable = false)
    private String board;

    @Column(nullable = false)
    private String cycle;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    @Builder.Default
    private long score = 0;

    /** Desempate: entre scores iguais, menor tiebreak fica na frente (ex.: tempo de resolução). */
    @Column(nullable = false)
    @Builder.Default
    private long tiebreak = 0;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
