package com.platform.modules.exams.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "answers")
@Getter @Setter @NoArgsConstructor
public class QuestionOption {

    @Id
    @Column(name = "answer_id")
    private UUID answerId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private Question question;

    @Column(name = "label")
    private String label;

    @Column(name = "statement", nullable = false)
    private String statement;

    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    @Column(name = "position", nullable = false)
    private int position;

    /** Comentário/explicação da alternativa (exibido na revisão do simulado). */
    @Column(name = "comment")
    private String comment;
}
