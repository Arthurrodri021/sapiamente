package com.platform.modules.plans.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "plans")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Plan {

    @Id
    @Column(name = "plan_id")
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal price = BigDecimal.ZERO;

    @Column(name = "billing_cycle", nullable = false)
    @Builder.Default
    private String billingCycle = "NONE";

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    /** Produto de assinatura no Google Play (nulo = plano não vendido no app). */
    @Column(name = "google_product_id")
    private String googleProductId;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @Builder.Default
    private List<PlanFeature> features = new ArrayList<>();
}
