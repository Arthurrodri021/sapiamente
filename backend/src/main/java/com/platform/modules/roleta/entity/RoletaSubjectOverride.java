package com.platform.modules.roleta.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Customização de uma trilha por disciplina (virtual): sobrescreve nome/emoji/descrição e o
 * gate FREE|PREMIUM. Chave = o próprio subject. Sem override, a trilha usa os padrões automáticos.
 */
@Entity
@Table(name = "roleta_subject_overrides")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RoletaSubjectOverride {

    @Id
    @Column(name = "subject")
    private String subject;

    @Column(name = "name")
    private String name;

    @Column(name = "emoji")
    private String emoji;

    @Column(name = "description")
    private String description;

    @Column(name = "plan_gate", nullable = false)
    @Builder.Default
    private String planGate = "FREE";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
