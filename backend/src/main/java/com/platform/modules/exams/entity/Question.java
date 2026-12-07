package com.platform.modules.exams.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "questions")
@Getter @Setter @NoArgsConstructor
public class Question {

    @Id
    @Column(name = "question_id")
    private UUID questionId;

    @Column(name = "exam_id")
    private UUID examId;

    @Column(name = "question_code", nullable = false, unique = true)
    private String questionCode;

    /** questionCode original do JSON de import (antes de qualquer transformação de unicidade). */
    @Column(name = "source_question_code")
    private String sourceQuestionCode;

    /**
     * CO_ITEM do INEP (chave de ligação com os parâmetros TRI dos microdados). Preenchido pelo
     * fluxo "JSON x TRI ENEM"; o {@link #questionCode} preserva o código original do JSON.
     */
    @Column(name = "co_item")
    private String coItem;

    @Column(name = "statement")
    private String statement;

    // language e question_type viraram VARCHAR em V26 (eram enums nativos do Postgres).
    @Column(name = "language", nullable = false)
    private String language = "pt_br";

    @Column(name = "question_type", nullable = false)
    private String questionType = "single";

    /** Campo auxiliar do JSON de origem (ex.: "ingles", "espanhol"). */
    @Column(name = "option_text")
    private String optionText;

    @Column(name = "difficulty")
    private String difficulty;

    @Column(name = "subject")
    private String subject;

    /** Ordem da questão na prova (1..N, na sequência do import). Independe do question_code (= CO_ITEM). */
    @Column(name = "position")
    private Integer position;

    /** Observação interna da questão (admin-only). Nunca exposta ao aluno. */
    @Column(name = "internal_note")
    private String internalNote;

    @Column(name = "created_at")
    private Instant createdAt;

    /** Metadados internos chave-valor (tabela question_metadata, admin-only). Nunca expostos ao aluno. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "question_metadata", joinColumns = @JoinColumn(name = "question_id"))
    @MapKeyColumn(name = "meta_key")
    @Column(name = "meta_value")
    private Map<String, String> metadata = new HashMap<>();

    /** Tags livres da questão (tabela question_tags). */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "question_tags", joinColumns = @JoinColumn(name = "question_id"))
    @Column(name = "tag")
    private Set<String> tags = new HashSet<>();

    @OneToMany(mappedBy = "question", fetch = FetchType.LAZY)
    @OrderBy("position ASC")
    private List<QuestionOption> options = new ArrayList<>();
}
