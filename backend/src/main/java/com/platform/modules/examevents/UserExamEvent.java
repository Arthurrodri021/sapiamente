package com.platform.modules.examevents;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Prova que o aluno marcou que vai prestar. Ver V95. */
@Entity
@Table(name = "user_exam_events",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "exam_event_id"}))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserExamEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exam_event_id", nullable = false)
    private UUID examEventId;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
