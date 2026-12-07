package com.platform.modules.roleta;

import com.platform.modules.roleta.dto.RoletaStatsResponse;
import com.platform.modules.roleta.entity.RoletaSession;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoletaStatsServiceTest {

    @Mock RoletaSessionRepository sessionRepository;
    @Mock RoletaSessionAnswerRepository answerRepository;
    @Mock UserRepository userRepository;
    @InjectMocks RoletaStatsService service;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        User user = User.builder().id(userId).name("Ana").email("ana@x.com").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
    }

    private RoletaSession finished(int answered, int correct, int xp, int coins, int streak, Instant at) {
        RoletaSession s = new RoletaSession();
        s.setUserId(userId);
        s.setStatus("FINISHED");
        s.setTotalAnswered(answered);
        s.setTotalCorrect(correct);
        s.setSessionXp(xp);
        s.setSessionCoins(coins);
        s.setCorrectStreak(streak);
        s.setFinishedAt(at);
        return s;
    }

    @Test
    void getStats_agregaTotaisAcuraciaEArea() {
        when(sessionRepository.findByUserIdAndStatus(userId, "FINISHED")).thenReturn(List.of(
            finished(10, 6, 120, 24, 4, Instant.parse("2026-07-01T12:00:00Z")),
            finished(5, 5, 100, 20, 5, Instant.parse("2026-07-02T12:00:00Z"))
        ));
        when(answerRepository.findSubjectStatsForUser(userId)).thenReturn(List.of(
            new Object[]{"Matemática", 8L, 5L},
            new Object[]{"Ciências Humanas", 7L, 6L}
        ));

        RoletaStatsResponse r = service.getStats("ana@x.com");

        assertThat(r.totalSessions()).isEqualTo(2);
        assertThat(r.totalAnswered()).isEqualTo(15);
        assertThat(r.totalCorrect()).isEqualTo(11);
        assertThat(r.totalXp()).isEqualTo(220);
        assertThat(r.totalCoins()).isEqualTo(44);
        assertThat(r.bestStreak()).isEqualTo(5);
        assertThat(r.accuracyPercent()).isEqualTo(73.33);
        // dois dias distintos
        assertThat(r.accuracyByDay()).hasSize(2);
        // áreas: Matemática→EXATAS, Ciências Humanas→HUMANAS
        assertThat(r.byArea()).extracting(RoletaStatsResponse.AreaStat::area)
            .containsExactlyInAnyOrder("EXATAS", "HUMANAS");
    }

    @Test
    void getStats_semSessoes_retornaZeros() {
        when(sessionRepository.findByUserIdAndStatus(userId, "FINISHED")).thenReturn(List.of());
        when(answerRepository.findSubjectStatsForUser(userId)).thenReturn(List.of());

        RoletaStatsResponse r = service.getStats("ana@x.com");

        assertThat(r.totalSessions()).isZero();
        assertThat(r.accuracyPercent()).isZero();
        assertThat(r.accuracyByDay()).isEmpty();
        assertThat(r.byArea()).isEmpty();
    }
}
