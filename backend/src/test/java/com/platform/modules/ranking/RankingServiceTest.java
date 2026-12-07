package com.platform.modules.ranking;

import com.platform.modules.ranking.dto.LeaderboardResponse;
import com.platform.modules.ranking.entity.RankingEntry;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    @Mock RankingEntryRepository repository;
    @Mock UserRepository userRepository;
    @Mock com.platform.modules.profile.UserAvatarRepository userAvatarRepository;
    @Mock SettingsService settingsService;

    private RankingService service;
    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RankingService(repository, userRepository, userAvatarRepository, settingsService);
        lenient().when(settingsService.getZone()).thenReturn(BR);
        lenient().when(userAvatarRepository.findExistingIds(org.mockito.ArgumentMatchers.any()))
            .thenReturn(java.util.Set.of());
    }

    @Test
    void record_max_newEntry_savesValue() {
        when(repository.findByBoardAndCycleAndUserId(eq("SURVIVAL"), anyString(), eq(userId)))
            .thenReturn(Optional.empty());

        service.record("SURVIVAL", RankingPeriod.WEEKLY, userId, 12, 0, RankingService.Mode.MAX);

        ArgumentCaptor<RankingEntry> cap = ArgumentCaptor.forClass(RankingEntry.class);
        verify(repository).save(cap.capture());
        assertThat(cap.getValue().getScore()).isEqualTo(12);
    }

    @Test
    void record_max_lowerThanExisting_isNoOp() {
        RankingEntry existing = RankingEntry.builder().id(UUID.randomUUID())
            .board("SURVIVAL").userId(userId).score(20).build();
        when(repository.findByBoardAndCycleAndUserId(anyString(), anyString(), eq(userId)))
            .thenReturn(Optional.of(existing));

        service.record("SURVIVAL", RankingPeriod.WEEKLY, userId, 15, 0, RankingService.Mode.MAX);

        verify(repository, never()).save(any());
    }

    @Test
    void record_add_accumulates() {
        RankingEntry existing = RankingEntry.builder().id(UUID.randomUUID())
            .board("MARATHON").userId(userId).score(100).build();
        when(repository.findByBoardAndCycleAndUserId(anyString(), anyString(), eq(userId)))
            .thenReturn(Optional.of(existing));

        service.record("MARATHON", RankingPeriod.WEEKLY, userId, 30, 0, RankingService.Mode.ADD);

        ArgumentCaptor<RankingEntry> cap = ArgumentCaptor.forClass(RankingEntry.class);
        verify(repository).save(cap.capture());
        assertThat(cap.getValue().getScore()).isEqualTo(130);
    }

    @Test
    void leaderboard_ranksTop_andMarksCaller() {
        UUID other = UUID.randomUUID();
        when(repository.findByBoardAndCycleOrderByScoreDescTiebreakAscUpdatedAtAsc(eq("SURVIVAL"), anyString(), any()))
            .thenReturn(List.of(
                RankingEntry.builder().userId(other).score(50).build(),
                RankingEntry.builder().userId(userId).score(30).build()));
        when(userRepository.findAllById(any())).thenReturn(List.of(
            User.builder().id(other).name("Bruno").build(),
            User.builder().id(userId).name("Ana").build()));
        when(userRepository.findByEmail("ana@x.com"))
            .thenReturn(Optional.of(User.builder().id(userId).name("Ana").build()));

        LeaderboardResponse r = service.leaderboard("SURVIVAL", RankingPeriod.WEEKLY, 20, "ana@x.com");

        assertThat(r.top()).hasSize(2);
        assertThat(r.top().get(0).rank()).isEqualTo(1);
        assertThat(r.top().get(0).name()).isEqualTo("Bruno");
        assertThat(r.top().get(1).isMe()).isTrue();
        assertThat(r.me()).isNotNull();
        assertThat(r.me().rank()).isEqualTo(2);
    }

    @Test
    void leaderboard_callerOutsideTop_computesPosition() {
        UUID other = UUID.randomUUID();
        when(repository.findByBoardAndCycleOrderByScoreDescTiebreakAscUpdatedAtAsc(anyString(), anyString(), any()))
            .thenReturn(List.of(RankingEntry.builder().userId(other).score(99).build()));
        when(userRepository.findAllById(any()))
            .thenReturn(List.of(User.builder().id(other).name("Bruno").build()));
        when(userRepository.findByEmail("ana@x.com"))
            .thenReturn(Optional.of(User.builder().id(userId).name("Ana").build()));
        when(repository.findByBoardAndCycleAndUserId(anyString(), anyString(), eq(userId)))
            .thenReturn(Optional.of(RankingEntry.builder().userId(userId).score(10).build()));
        when(repository.countByBoardAndCycleAndScoreGreaterThan(anyString(), anyString(), eq(10L)))
            .thenReturn(7L);

        LeaderboardResponse r = service.leaderboard("SURVIVAL", RankingPeriod.WEEKLY, 20, "ana@x.com");

        assertThat(r.top()).hasSize(1);
        assertThat(r.me()).isNotNull();
        assertThat(r.me().rank()).isEqualTo(8); // 7 acima + 1
        assertThat(r.me().isMe()).isTrue();
    }
}
