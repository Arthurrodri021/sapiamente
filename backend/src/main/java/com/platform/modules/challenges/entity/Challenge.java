package com.platform.modules.challenges.entity;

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
import java.util.Set;
import java.util.UUID;

/**
 * Desafio/meta gerenciado pelo admin (scaffold). {@code scope} e {@code goalType} sao
 * enum-as-VARCHAR: guardam o nome do valor e sao validados na aplicacao. O motor do aluno
 * (progresso + recompensa) e a tabela user_challenges sao fase futura.
 */
@Entity
@Table(name = "challenges")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Challenge {

    // Catalogo de escopos (fechado por ora).
    public static final String SCOPE_DAILY = "DAILY";
    public static final String SCOPE_WEEKLY = "WEEKLY";
    public static final Set<String> SCOPES = Set.of(SCOPE_DAILY, SCOPE_WEEKLY);

    // Catalogo ABERTO de metas — o motor futuro pode estender sem migration.
    public static final String GOAL_ANSWER_QUESTIONS = "ANSWER_QUESTIONS";
    public static final String GOAL_FINISH_SIMULADO = "FINISH_SIMULADO";
    public static final String GOAL_CORRECT_STREAK = "CORRECT_STREAK";
    public static final String GOAL_KEEP_STREAK = "KEEP_STREAK";
    public static final Set<String> GOAL_TYPES = Set.of(
        GOAL_ANSWER_QUESTIONS, GOAL_FINISH_SIMULADO, GOAL_CORRECT_STREAK, GOAL_KEEP_STREAK);

    // Metas baseadas em questão que aceitam filtro de conteúdo (disciplina). As demais
    // (simulado inteiro / ofensiva por dias) são agnósticas de conteúdo.
    public static final Set<String> CONTENT_AWARE_GOALS = Set.of(GOAL_ANSWER_QUESTIONS, GOAL_CORRECT_STREAK);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "challenge_id")
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String title;

    @Column
    private String description;

    @Column(name = "scope", nullable = false)
    private String scope;

    @Column(name = "goal_type", nullable = false)
    private String goalType;

    @Column(name = "goal_target", nullable = false)
    private int goalTarget;

    /**
     * Filtro de conteúdo (disciplina/subject). Quando não nulo, o motor só conta eventos de
     * questão cujo subject casa com este valor (metas ANSWER_QUESTIONS / CORRECT_STREAK).
     * Nulo = qualquer conteúdo. Metas de simulado/ofensiva ignoram o filtro.
     */
    @Column(name = "content_filter")
    private String contentFilter;

    @Column(name = "reward_xp", nullable = false)
    @Builder.Default
    private int rewardXp = 0;

    @Column(name = "reward_coins", nullable = false)
    @Builder.Default
    private int rewardCoins = 0;

    @Column(name = "starts_at")
    private LocalDate startsAt;

    @Column(name = "ends_at")
    private LocalDate endsAt;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
