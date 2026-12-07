package com.platform.modules.exams.entity;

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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Parâmetros TRI (a, b, c, D) de uma questão — carregados "à parte" (TRI_REGRAS §2.2).
 * {@code status} CALIBRATED entra no cálculo; NOT_CALIBRATED/ANNULLED ficam de fora.
 * {@code dScale} = D usado na calibração desse lote (REGRA D). {@code area} = área do ENEM.
 */
@Entity
@Table(name = "question_tri_params")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionTriParam {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "question_id", nullable = false, unique = true)
    private UUID questionId;

    @Column(name = "param_a")
    private Double a;

    @Column(name = "param_b")
    private Double b;

    @Column(name = "param_c")
    private Double c;

    @Column(name = "d_scale", nullable = false)
    @Builder.Default
    private double dScale = 1.0;

    @Column(nullable = false)
    @Builder.Default
    private String status = "CALIBRATED";

    @Column
    private String area;

    @Column
    private String source;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
