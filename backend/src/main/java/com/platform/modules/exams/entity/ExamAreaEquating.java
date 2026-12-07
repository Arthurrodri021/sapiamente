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
 * Coeficientes de equalização (linking) da nota TRI de uma prova, <b>por área</b>.
 *
 * <p>Transforma a nota bruta (métrica interna {@code 500 + 100·θ}) na escala oficial do INEP:
 * <pre>nota_oficial ≈ slope · nota_bruta + intercept</pre>
 *
 * Calculados offline (regressão sobre os microdados) e importados prontos — ver
 * {@code scripts/tri/gerar_equacao_enem.mjs}. Sem linha para (prova, área), a nota fica na
 * métrica interna e é rotulada como estimativa não equalizada.
 */
@Entity
@Table(name = "exam_area_equating")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamAreaEquating {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Column(nullable = false)
    private String area;

    @Column(nullable = false)
    private double slope;

    @Column(nullable = false)
    private double intercept;

    @Column
    private Double r;

    @Column
    private Double rmse;

    @Column(name = "n_sample")
    private Integer nSample;

    @Column
    private String source;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
