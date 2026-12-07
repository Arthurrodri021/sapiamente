package com.platform.modules.challenges;

import com.platform.modules.challenges.entity.UserChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserChallengeRepository extends JpaRepository<UserChallenge, UUID> {

    Optional<UserChallenge> findByUserIdAndChallengeIdAndCycle(UUID userId, UUID challengeId, String cycle);
}
