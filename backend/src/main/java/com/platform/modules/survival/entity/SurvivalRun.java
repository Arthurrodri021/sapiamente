package com.platform.modules.survival.entity;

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
 * Uma rodada de Morte Súbita (Dinâmica 3). 1 vida: o primeiro erro leva o status a FINISHED.
 * {@code streak} = acertos consecutivos até aqui; {@code currentQuestionId} = a questão pendente
 * (servida sem gabarito); {@code seenQuestionIds} = CSV de ids já mostrados (anti-repetição).
 */
@Entity
@Table(name = "survival_runs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurvivalRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "run_id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    @Builder.Default
    private String status = "IN_PROGRESS";

    @Column(nullable = false)
    @Builder.Default
    private int streak = 0;

    @Column(name = "current_question_id")
    private UUID currentQuestionId;

    @Column(name = "current_difficulty")
    private String currentDifficulty;

    @Column(name = "seen_question_ids", nullable = false)
    @Builder.Default
    private String seenQuestionIds = "";

    @Column(name = "started_at", nullable = false)
    @Builder.Default
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;
}
