package com.platform.modules.reports.entity;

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
 * Registro de auditoria de uma resolução de questão reportada (histórico de moderação).
 * Gravado ao "revisar" (dispensar) ou "remover" uma questão. Independente de {@code questions}
 * — a ação "remover" exclui a questão e as denúncias em cascata, então o histórico guarda um
 * snapshot do enunciado/disciplina e a contagem de denúncias resolvidas.
 */
@Entity
@Table(name = "question_report_resolutions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionReportResolution {

    public static final String ACTION_REVISADO = "REVISADO";
    public static final String ACTION_REMOVIDO = "REMOVIDO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "resolution_id")
    private UUID id;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Column
    private String statement;

    @Column
    private String subject;

    @Column(name = "reports_count", nullable = false)
    private int reportsCount;

    @Column(name = "top_reason")
    private String topReason;

    @Column(nullable = false)
    private String action;

    @Column(name = "resolved_by")
    private String resolvedBy;

    @Column(name = "resolved_at", nullable = false)
    @Builder.Default
    private Instant resolvedAt = Instant.now();
}
