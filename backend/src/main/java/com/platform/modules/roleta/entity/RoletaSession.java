package com.platform.modules.roleta.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "roleta_sessions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RoletaSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "trilha_id", nullable = false)
    private String trilhaId;

    @Column(nullable = false)
    @Builder.Default
    private String status = "IN_PROGRESS";

    @Column(nullable = false)
    @Builder.Default
    private int diff = 0;

    @Column(nullable = false)
    @Builder.Default
    private int consecutivos = 0;

    @Column(name = "session_xp", nullable = false)
    @Builder.Default
    private int sessionXp = 0;

    @Column(name = "session_coins", nullable = false)
    @Builder.Default
    private int sessionCoins = 0;

    @Column(name = "lives_remaining", nullable = false)
    @Builder.Default
    private int livesRemaining = 5;

    @Column(name = "total_answered", nullable = false)
    @Builder.Default
    private int totalAnswered = 0;

    @Column(name = "total_correct", nullable = false)
    @Builder.Default
    private int totalCorrect = 0;

    /** Sequência crua de acertos na sessão (não zera ao subir de dificuldade) — conquista Gênio. */
    @Column(name = "correct_streak", nullable = false)
    @Builder.Default
    private int correctStreak = 0;

    /** Sequência crua de erros na sessão — conquista Preciso de Ajuda. */
    @Column(name = "wrong_streak", nullable = false)
    @Builder.Default
    private int wrongStreak = 0;

    @Column(nullable = false)
    @Builder.Default
    private boolean abandoned = false;

    /**
     * Abre um novo ciclo da trilha (refazer trilha concluída / "Recomeçar"): progresso e questões
     * já respondidas da trilha passam a contar só a partir desta sessão.
     */
    @Column(name = "cycle_start", nullable = false)
    @Builder.Default
    private boolean cycleStart = false;

    @Column(name = "started_at", nullable = false)
    @Builder.Default
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
