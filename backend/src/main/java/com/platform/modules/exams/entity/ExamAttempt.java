package com.platform.modules.exams.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_attempts")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExamAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exam_id")
    private UUID examId;

    @Column(name = "exam_title")
    private String examTitle;

    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = "IN_PROGRESS";

    @Column(name = "correct_answers")
    private int correctAnswers;

    @Column(name = "total_questions")
    private int totalQuestions;

    /** Língua estrangeira escolhida (en|es); NULL = prova sem seleção de língua. */
    @Column(name = "selected_language")
    private String selectedLanguage;

    @Column(name = "percentage")
    private double percentage;

    @Column(name = "started_at")
    @Builder.Default
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "time_remaining_seconds")
    private Integer timeRemainingSeconds;

    /** Quando o snapshot de tempo foi gravado (âncora para o cálculo do restante). */
    @Column(name = "timer_updated_at")
    private Instant timerUpdatedAt;

    /** Se o cronômetro está correndo (true) ou pausado/congelado (false). */
    @Column(name = "timer_running")
    @Builder.Default
    private Boolean timerRunning = true;

    /** Nota liberada para o Free por anúncio Premiado (null = segue ofuscada). */
    @Column(name = "score_unlocked_at")
    private Instant scoreUnlockedAt;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();
}
