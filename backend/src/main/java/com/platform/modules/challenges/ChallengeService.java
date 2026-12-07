package com.platform.modules.challenges;

import com.platform.modules.challenges.dto.StudentChallengeResponse;
import com.platform.modules.challenges.entity.Challenge;
import com.platform.modules.challenges.entity.UserChallenge;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Visão do aluno das metas ativas: as metas do admin válidas hoje + o progresso dele no ciclo. */
@Service
@RequiredArgsConstructor
public class ChallengeService {

    private final UserRepository userRepository;
    private final ChallengeRepository challengeRepository;
    private final UserChallengeRepository userChallengeRepository;
    private final SettingsService settingsService;

    @Transactional(readOnly = true)
    public List<StudentChallengeResponse> listForUser(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
        LocalDate today = LocalDate.now(settingsService.getZone());

        return challengeRepository.findActiveValidOn(today).stream()
            .map(c -> toResponse(user.getId(), c, today))
            .toList();
    }

    private StudentChallengeResponse toResponse(UUID userId, Challenge c, LocalDate today) {
        String cycle = cycleFor(c.getScope(), today);
        UserChallenge uc = userChallengeRepository
            .findByUserIdAndChallengeIdAndCycle(userId, c.getId(), cycle).orElse(null);
        int progress = uc == null ? 0 : Math.min(uc.getProgress(), c.getGoalTarget());
        boolean completed = uc != null && uc.getCompletedAt() != null;
        return new StudentChallengeResponse(
            c.getCode(), c.getTitle(), c.getDescription(), c.getScope(), c.getGoalType(),
            c.getGoalTarget(), progress, completed, c.getRewardXp(), c.getRewardCoins(), c.getEndsAt());
    }

    private String cycleFor(String scope, LocalDate today) {
        RankingPeriod period = Challenge.SCOPE_WEEKLY.equals(scope) ? RankingPeriod.WEEKLY : RankingPeriod.DAILY;
        return period.cycleKey(today);
    }
}
