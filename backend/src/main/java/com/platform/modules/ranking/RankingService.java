package com.platform.modules.ranking;

import com.platform.modules.ranking.dto.LeaderboardResponse;
import com.platform.modules.ranking.dto.LeaderboardResponse.Entry;
import com.platform.modules.profile.UserAvatarRepository;
import com.platform.modules.ranking.entity.RankingEntry;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fundação de ranking: registra pontuações e consulta o placar de um board/ciclo. As dinâmicas
 * (Desafios Diários, Sobrevivência, Maratona) alimentam este serviço; a UI consome o placar.
 */
@Service
@RequiredArgsConstructor
public class RankingService {

    /** MAX = mantém o melhor da janela (recorde); ADD = acumula (pontos cumulativos). */
    public enum Mode { MAX, ADD }

    private static final int MAX_LIMIT = 100;

    private final RankingEntryRepository repository;
    private final UserRepository userRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final SettingsService settingsService;

    @Transactional
    public void record(String board, RankingPeriod period, UUID userId, long value, long tiebreak, Mode mode) {
        if (value <= 0 && mode == Mode.ADD) return;
        String cycle = period.cycleKey(today());
        RankingEntry entry = repository.findByBoardAndCycleAndUserId(board, cycle, userId)
            .orElseGet(() -> RankingEntry.builder().board(board).cycle(cycle).userId(userId).build());
        boolean isNew = entry.getId() == null;

        if (mode == Mode.ADD) {
            entry.setScore(entry.getScore() + value);
            entry.setTiebreak(tiebreak);
            repository.save(entry);
            return;
        }
        // MAX: mantém o melhor — score maior; empate no score → menor tiebreak (ex.: mais rápido).
        boolean better = isNew || value > entry.getScore()
            || (value == entry.getScore() && tiebreak < entry.getTiebreak());
        if (!better) return;
        entry.setScore(value);
        entry.setTiebreak(tiebreak);
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse leaderboard(String board, RankingPeriod period, int limit, String callerEmail) {
        String cycle = period.cycleKey(today());
        int cap = Math.max(1, Math.min(limit, MAX_LIMIT));
        UUID callerId = userRepository.findByEmail(callerEmail).map(User::getId).orElse(null);

        List<RankingEntry> topEntries = repository
            .findByBoardAndCycleOrderByScoreDescTiebreakAscUpdatedAtAsc(board, cycle, PageRequest.of(0, cap));
        List<UUID> ids = new ArrayList<>(topEntries.stream().map(RankingEntry::getUserId).toList());
        if (callerId != null && !ids.contains(callerId)) ids.add(callerId);
        Map<UUID, String> names = namesOf(ids);
        Set<UUID> withAvatar = ids.isEmpty() ? Set.of() : userAvatarRepository.findExistingIds(ids);

        List<Entry> top = new ArrayList<>();
        int rank = 1;
        for (RankingEntry e : topEntries) {
            UUID uid = e.getUserId();
            top.add(new Entry(rank++, uid.toString(), names.getOrDefault(uid, "—"),
                withAvatar.contains(uid), e.getScore(), uid.equals(callerId)));
        }

        Entry me = top.stream().filter(Entry::isMe).findFirst().orElse(null);
        if (me == null && callerId != null) {
            RankingEntry mine = repository.findByBoardAndCycleAndUserId(board, cycle, callerId).orElse(null);
            if (mine != null) {
                int position = (int) (repository
                    .countByBoardAndCycleAndScoreGreaterThan(board, cycle, mine.getScore()) + 1);
                me = new Entry(position, callerId.toString(), names.getOrDefault(callerId, "Você"),
                    withAvatar.contains(callerId), mine.getScore(), true);
            }
        }
        return new LeaderboardResponse(board, period.name(), cycle, top, me);
    }

    /** Posição do usuário no board/ciclo (1-based); 0 se ele ainda não pontuou nesta janela. */
    @Transactional(readOnly = true)
    public int rankOf(String board, RankingPeriod period, UUID userId) {
        String cycle = period.cycleKey(today());
        return repository.findByBoardAndCycleAndUserId(board, cycle, userId)
            .map(e -> (int) (repository
                .countByBoardAndCycleAndScoreGreaterThan(board, cycle, e.getScore()) + 1))
            .orElse(0);
    }

    private Map<UUID, String> namesOf(List<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return userRepository.findAllById(ids).stream()
            .collect(Collectors.toMap(User::getId, User::getName, (a, b) -> a));
    }

    private LocalDate today() {
        return LocalDate.now(settingsService.getZone());
    }
}
