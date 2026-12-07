package com.platform.modules.roleta.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Roleta curada pelo admin. Coexiste com as trilhas virtuais (derivadas do subject).
 * {@code planGate} controla FREE|PREMIUM e {@code selectionMode} define como as questões
 * são resolvidas: por {@code tags} (TAGS) ou por {@code questionIds} explícitos (QUESTIONS).
 */
@Entity
@Table(name = "roleta_trilhas")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RoletaTrilha {

    public static final String GATE_FREE = "FREE";
    public static final String GATE_PREMIUM = "PREMIUM";
    public static final String MODE_TAGS = "TAGS";
    public static final String MODE_QUESTIONS = "QUESTIONS";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    @Builder.Default
    private String emoji = "📖";

    @Column
    private String description;

    @Column(name = "area")
    private String area;

    @Column(name = "plan_gate", nullable = false)
    @Builder.Default
    private String planGate = GATE_FREE;

    @Column(name = "selection_mode", nullable = false)
    private String selectionMode;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(nullable = false)
    @Builder.Default
    private int position = 0;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "roleta_trilha_tags", joinColumns = @JoinColumn(name = "trilha_id"))
    @Column(name = "tag")
    @Builder.Default
    private Set<String> tags = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "roleta_trilha_questions", joinColumns = @JoinColumn(name = "trilha_id"))
    @Column(name = "question_id")
    @Builder.Default
    private Set<UUID> questionIds = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
