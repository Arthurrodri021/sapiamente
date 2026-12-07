package com.platform.modules.marathon.entity;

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

import java.time.Instant;
import java.util.UUID;

/**
 * Uma sessão de Maratona (Dinâmica 2) — endless. {@code combo} = acertos consecutivos (zera ao errar,
 * não encerra); {@code sessionPoints} = pontos ganhos nesta sessão; {@code currentQuestionId} = a
 * questão pendente (servida sem gabarito); {@code seenQuestionIds} = CSV anti-repetição (reinicia ao
 * esgotar o acervo, mantendo o modo endless).
 */
@Entity
@Table(name = "marathon_sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MarathonSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "session_id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    @Builder.Default
    private String status = "IN_PROGRESS";

    @Column(nullable = false)
    @Builder.Default
    private int combo = 0;

    @Column(name = "session_points", nullable = false)
    @Builder.Default
    private long sessionPoints = 0;

    @Column(name = "total_correct", nullable = false)
    @Builder.Default
    private int totalCorrect = 0;

    @Column(name = "total_answered", nullable = false)
    @Builder.Default
    private int totalAnswered = 0;

    @Column(name = "current_question_id")
    private UUID currentQuestionId;

    @Column(name = "seen_question_ids", nullable = false)
    @Builder.Default
    private String seenQuestionIds = "";

    @Column(name = "started_at", nullable = false)
    @Builder.Default
    private Instant startedAt = Instant.now();

    @Column(name = "ended_at")
    private Instant endedAt;
}
