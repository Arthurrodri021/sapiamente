package com.platform.modules.rewards;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Um dia em que o usuário acessou a plataforma e se coletou a recompensa diária daquele dia. */
@Entity
@Table(name = "user_activity_days",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "activity_date"}))
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserActivityDay {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "activity_date", nullable = false)
    private LocalDate activityDate;

    /** NULL = acessou mas não coletou o presente do dia. */
    @Column(name = "reward_claimed_at")
    private Instant rewardClaimedAt;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
