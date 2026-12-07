package com.platform.modules.powerup.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Catálogo de power-ups da Trilha (parametrizável). */
@Entity
@Table(name = "power_ups")
@Getter @Setter @NoArgsConstructor
public class PowerUp {

    @Id
    @Column(name = "code")
    private String code;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "icon")
    private String icon;

    /** COMMON | RARE | EPIC */
    @Column(name = "rarity", nullable = false)
    private String rarity = "COMMON";

    /** Peso no sorteio ponderado (maior = mais provável). */
    @Column(name = "weight", nullable = false)
    private int weight = 100;

    /** Quando true, só entra no sorteio para plano Free (ex.: coração). */
    @Column(name = "free_only", nullable = false)
    private boolean freeOnly = false;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "position", nullable = false)
    private int position = 0;
}
