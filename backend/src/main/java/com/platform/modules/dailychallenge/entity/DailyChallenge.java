package com.platform.modules.dailychallenge.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Bloco fixo de questões de um dia (o mesmo para todos os usuários). */
@Entity
@Table(name = "daily_challenges")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyChallenge {

    @Id
    @Column(name = "challenge_date")
    private LocalDate challengeDate;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "daily_challenge_questions",
        joinColumns = @JoinColumn(name = "challenge_date"))
    @OrderColumn(name = "position")
    @Column(name = "question_id")
    @Builder.Default
    private List<UUID> questionIds = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
