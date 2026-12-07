package com.platform.modules.dailychallenge.entity;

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
import java.time.LocalDate;
import java.util.UUID;

/** Tentativa de um usuário no desafio do dia — única por (usuário, data). */
@Entity
@Table(name = "daily_challenge_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyChallengeAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "attempt_id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "challenge_date", nullable = false)
    private LocalDate challengeDate;

    @Column(name = "started_at", nullable = false)
    @Builder.Default
    private Instant startedAt = Instant.now();

    /** null = em andamento; preenchido = concluído. */
    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "correct_count", nullable = false)
    @Builder.Default
    private int correctCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private int total = 0;

    @Column(name = "time_ms", nullable = false)
    @Builder.Default
    private long timeMs = 0;

    @Column(nullable = false)
    @Builder.Default
    private long score = 0;

    /** Respostas do usuário para a revisão: "questionId:optionId,questionId:optionId". */
    @Column(name = "selected_answers")
    private String selectedAnswers;
}
