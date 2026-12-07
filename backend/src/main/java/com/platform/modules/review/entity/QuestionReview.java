package com.platform.modules.review.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Item da fila de revisão espaçada (Leitner) de um usuário: uma questão que ele errou e ainda não
 * dominou. {@code box} 1..5, {@code nextDueAt} = quando volta pra revisão, {@code masteredAt} != null
 * quando saiu da fila. Uma linha por (usuário, questão).
 */
@Entity
@Table(name = "question_reviews")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "review_id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Column(nullable = false)
    @Builder.Default
    private int box = 1;

    @Column(name = "next_due_at", nullable = false)
    private Instant nextDueAt;

    @Column(name = "wrong_count", nullable = false)
    @Builder.Default
    private int wrongCount = 0;

    @Column(name = "last_source")
    private String lastSource;

    @Column(name = "mastered_at")
    private Instant masteredAt;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
