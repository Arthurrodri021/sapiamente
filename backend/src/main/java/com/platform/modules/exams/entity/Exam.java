package com.platform.modules.exams.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "exams")
@Getter @Setter @NoArgsConstructor
public class Exam {

    @Id
    @Column(name = "exam_id")
    private UUID examId;

    @Column(name = "exam_code", nullable = false, unique = true)
    private String examCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "year")
    private Integer year;

    @Column(name = "exam_type")
    private String examType;

    @Column(name = "exam_day")
    private Integer examDay;

    @Column(name = "duration")
    private Integer duration;

    @Column(name = "status", nullable = false)
    private String status = "PUBLISHED";

    /** Prova com seleção de língua estrangeira (ENEM/FUVEST): aluno escolhe inglês ou espanhol. */
    @Column(name = "has_language_selection", nullable = false)
    private boolean hasLanguageSelection = false;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    /** Tags livres da prova (tabela exam_tags). */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "exam_tags", joinColumns = @JoinColumn(name = "exam_id"))
    @Column(name = "tag")
    private Set<String> tags = new HashSet<>();
}
