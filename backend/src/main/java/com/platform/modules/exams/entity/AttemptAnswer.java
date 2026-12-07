package com.platform.modules.exams.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "attempt_answers",
    uniqueConstraints = @UniqueConstraint(columnNames = {"attempt_id", "question_id"})
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id")
    private UUID id;

    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    /** Primeira alternativa marcada (compatibilidade / questão de escolha única). */
    @Column(name = "selected_option_id", nullable = false)
    private UUID selectedOptionId;

    /** Conjunto completo de alternativas marcadas (CSV de UUIDs) — múltipla escolha. */
    @Column(name = "selected_option_ids", length = 1024)
    private String selectedOptionIds;

    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    @Column(name = "time_spent_seconds")
    @Builder.Default
    private int timeSpentSeconds = 0;

    @Column(name = "answered_at")
    @Builder.Default
    private Instant answeredAt = Instant.now();
}
