package com.platform.modules.dailychallenge;

import com.platform.modules.dailychallenge.entity.DailyChallengeAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface DailyChallengeAttemptRepository extends JpaRepository<DailyChallengeAttempt, UUID> {

    Optional<DailyChallengeAttempt> findByUserIdAndChallengeDate(UUID userId, LocalDate challengeDate);

    /** Posição no ranking do dia: quantos concluíram com score maior (posição = contagem + 1). */
    long countByChallengeDateAndFinishedAtIsNotNullAndScoreGreaterThan(LocalDate challengeDate, long score);
}
