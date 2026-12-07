package com.platform.modules.ranking;

import com.platform.modules.profile.UserAvatarRepository;
import com.platform.modules.ranking.dto.PlayerCardResponse;
import com.platform.modules.ranking.dto.PlayerCardResponse.Ach;
import com.platform.modules.ranking.dto.PlayerCardResponse.RankRow;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.AchievementRepository;
import com.platform.shared.repository.UserAchievementRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cartão de jogador (hover no ranking): agrega nome + avatar, as posições do usuário em cada board
 * (no ciclo atual) e suas conquistas. Público — dados de um placar já são visíveis.
 */
@Service
@RequiredArgsConstructor
public class PublicPlayerService {

    private record Board(String id, RankingPeriod period, String label) {}

    private static final List<Board> BOARDS = List.of(
        new Board(RankingBoards.DAILY_CHALLENGE, RankingPeriod.DAILY, "Desafio Diário"),
        new Board(RankingBoards.SURVIVAL, RankingPeriod.WEEKLY, "Morte Súbita"),
        new Board(RankingBoards.MARATHON, RankingPeriod.WEEKLY, "Maratona"));

    private final UserRepository userRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final RankingEntryRepository rankingEntryRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final AchievementRepository achievementRepository;
    private final SettingsService settingsService;

    @Transactional(readOnly = true)
    public PlayerCardResponse getCard(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
        LocalDate today = LocalDate.now(settingsService.getZone());

        List<RankRow> rankings = new ArrayList<>();
        for (Board b : BOARDS) {
            String cycle = b.period().cycleKey(today);
            rankingEntryRepository.findByBoardAndCycleAndUserId(b.id(), cycle, userId).ifPresent(e -> {
                int rank = (int) (rankingEntryRepository
                    .countByBoardAndCycleAndScoreGreaterThan(b.id(), cycle, e.getScore()) + 1);
                rankings.add(new RankRow(b.id(), b.label(), rank, e.getScore()));
            });
        }

        Set<Integer> achIds = userAchievementRepository.findAchievementIdsByUserId(userId);
        List<Ach> achievements = achievementRepository.findAllById(achIds).stream()
            .map(a -> new Ach(a.getCode(), a.getName(), a.getIcon()))
            .toList();

        return new PlayerCardResponse(userId.toString(), user.getName(),
            userAvatarRepository.existsById(userId), rankings, achievements);
    }
}
