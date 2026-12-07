package com.platform.modules.powerup.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Registro de um power-up concedido no level-up. Sustenta o "dobrar via AD" idempotente. */
@Entity
@Table(name = "power_up_grants")
@Getter @Setter @NoArgsConstructor
public class PowerUpGrant {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "power_up_code", nullable = false)
    private String powerUpCode;

    @Column(name = "base_quantity", nullable = false)
    private int baseQuantity;

    @Column(name = "doubled", nullable = false)
    private boolean doubled = false;

    @Column(name = "trilha_key")
    private String trilhaKey;

    @Column(name = "trilha_level")
    private Integer trilhaLevel;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
