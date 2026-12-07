package com.platform.modules.ads;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Recompensa concedida por anúncio Premiado (rewarded) — auditoria + limite diário (V82). */
@Entity
@Table(name = "ad_reward_events")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdRewardEvent {

    public static final String TYPE_SIMULADO_START = "SIMULADO_START";
    public static final String TYPE_SCORE_UNLOCK = "SCORE_UNLOCK";
    /** Moedas do intersticial premiado da Trilha (app). */
    public static final String TYPE_TRILHA_COINS = "TRILHA_COINS";
    /** Corações ganhos por vídeo quando acabam (app). */
    public static final String TYPE_HEARTS = "HEARTS";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "reward_type", nullable = false, length = 40)
    private String rewardType;

    @Column(name = "reference", length = 100)
    private String reference;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
