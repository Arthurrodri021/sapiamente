package com.platform.modules.examevents;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Data de uma prova (ENEM, FUVEST, Etec…), cadastrada pelo admin. Ver V95. */
@Entity
@Table(name = "exam_events")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    /** Família da prova (ENEM, FUVEST, ETEC…). */
    @Column(name = "exam_type", nullable = false, length = 40)
    private String examType;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(length = 255)
    private String details;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
