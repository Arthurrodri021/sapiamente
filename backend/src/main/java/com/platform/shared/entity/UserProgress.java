package com.platform.shared.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "user_progress")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false)
    @Builder.Default
    private int xp = 0;

    @Column(nullable = false)
    @Builder.Default
    private int level = 1;

    @Column(name = "streak_days", nullable = false)
    @Builder.Default
    private int streakDays = 0;

    /** Maior streak já alcançado — nunca regride quando o streak atual reseta. */
    @Column(name = "longest_streak", nullable = false)
    @Builder.Default
    private int longestStreak = 0;

    @Column(nullable = false)
    @Builder.Default
    private int coins = 0;

    @Column(nullable = false)
    @Builder.Default
    private int lives = 5;

    @Column(name = "last_study_date")
    private LocalDate lastStudyDate;

    @Column(name = "last_login_bonus_date")
    private LocalDate lastLoginBonusDate;

    /** Vouchers de simulado grátis (PD-4): ganhos no presente semanal, consumidos no gate. */
    @Column(name = "free_simulado_vouchers", nullable = false)
    @Builder.Default
    private int freeSimuladoVouchers = 0;

    /** Dia atual no ciclo de recompensa (1–7); 0 = nunca coletou. Reseta a 1 ao pular um dia. */
    @Column(name = "reward_day_index", nullable = false)
    @Builder.Default
    private int rewardDayIndex = 0;

    /** Total de dias de recompensa coletados (cumulativo) — dispara o marco mensal a cada 30. */
    @Column(name = "reward_total_days", nullable = false)
    @Builder.Default
    private int rewardTotalDays = 0;

    /** Quando os corações serão reabastecidos ao máximo. NULL = cheios (sem janela ativa). */
    @Column(name = "hearts_reset_at")
    private Instant heartsResetAt;

    /** Nível global da Trilha (soma de acertos de todas as trilhas). Para ranking futuro. */
    @Column(name = "trilha_level", nullable = false)
    @Builder.Default
    private int trilhaLevel = 1;

    /** Total de acertos acumulados na Trilha (global). */
    @Column(name = "trilha_correct", nullable = false)
    @Builder.Default
    private int trilhaCorrect = 0;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Trava otimista (V101). Saldo de moedas, corações, vouchers e XP vivem nesta linha e eram
     * atualizados por read-modify-write: duas compras simultâneas com saldo para uma passavam as
     * duas (last-writer-wins). Agora a segunda escrita concorrente falha (409) e nada é gravado.
     */
    @Version
    @Column(name = "version")
    private Long version;
}
