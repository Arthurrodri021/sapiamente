package com.platform.modules.dailychallenge;

import com.platform.modules.dailychallenge.dto.DailyChallengeResponse;
import com.platform.modules.dailychallenge.dto.DailyChallengeReviewResponse;
import com.platform.modules.dailychallenge.dto.SubmitDailyChallengeRequest;
import com.platform.modules.dailychallenge.entity.DailyChallenge;
import com.platform.modules.dailychallenge.entity.DailyChallengeAttempt;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyChallengeServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock QuestionRepository questionRepository;
    @Mock DailyChallengeRepository challengeRepository;
    @Mock DailyChallengeAttemptRepository attemptRepository;
    @Mock RankingService rankingService;
    @Mock XpService xpService;
    @Mock SettingsService settingsService;
    @Mock ExamRepository examRepository;
    @Mock ChallengeProgressService challengeProgressService;

    private DailyChallengeService service;
    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");
    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        var reviewService = org.mockito.Mockito.mock(com.platform.modules.review.ReviewService.class);
        service = new DailyChallengeService(userRepository, userProgressRepository, questionRepository,
            reviewService, challengeRepository, attemptRepository, rankingService, xpService, settingsService,
            examRepository, challengeProgressService);
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(settingsService.getZone()).thenReturn(BR);
    }

    private Question question(UUID id, UUID correctOpt, UUID wrongOpt) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setStatement("Enunciado?");
        q.setSubject("Matemática");
        q.setDifficulty("MEDIUM");
        QuestionOption c = new QuestionOption();
        c.setAnswerId(correctOpt); c.setCorrect(true); c.setStatement("certa"); c.setPosition(0); c.setLabel("A");
        QuestionOption w = new QuestionOption();
        w.setAnswerId(wrongOpt); w.setCorrect(false); w.setStatement("errada"); w.setPosition(1); w.setLabel("B");
        q.setOptions(List.of(c, w));
        return q;
    }

    private DailyChallenge challenge(List<UUID> ids) {
        return DailyChallenge.builder().challengeDate(LocalDate.now(BR)).questionIds(new ArrayList<>(ids)).build();
    }

    @Test
    void getToday_noAttempt_startsClockAndReturnsQuestions() {
        UUID q1 = UUID.randomUUID(), q2 = UUID.randomUUID();
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(q1, q2))));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.empty());
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(
            question(q1, UUID.randomUUID(), UUID.randomUUID()),
            question(q2, UUID.randomUUID(), UUID.randomUUID())));

        DailyChallengeResponse r = service.getToday("ana@x.com");

        assertThat(r.status()).isEqualTo("IN_PROGRESS");
        assertThat(r.questions()).hasSize(2);
        assertThat(r.questions().get(0).options()).hasSize(2);
        verify(attemptRepository).save(any(DailyChallengeAttempt.class)); // relógio iniciado
    }

    @Test
    void getToday_deferStart_noAttempt_isAvailableWithoutQuestionsOrClock() {
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(UUID.randomUUID()))));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.empty());

        DailyChallengeResponse r = service.getToday("ana@x.com", true);

        assertThat(r.status()).isEqualTo("AVAILABLE");
        assertThat(r.questions()).isEmpty();
        verify(attemptRepository, never()).save(any()); // relógio NÃO iniciado só por abrir
        verify(questionRepository, never()).findWithOptionsByIds(any());
    }

    @Test
    void start_noAttempt_startsClockAndReturnsQuestions() {
        UUID q1 = UUID.randomUUID();
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(q1))));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.empty());
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(
            question(q1, UUID.randomUUID(), UUID.randomUUID())));

        DailyChallengeResponse r = service.start("ana@x.com");

        assertThat(r.status()).isEqualTo("IN_PROGRESS");
        assertThat(r.questions()).hasSize(1);
        verify(attemptRepository).save(any(DailyChallengeAttempt.class));
    }

    @Test
    void getToday_deferStart_alreadyStarted_returnsQuestionsWithoutRestartingClock() {
        UUID q1 = UUID.randomUUID();
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(q1))));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.of(
            DailyChallengeAttempt.builder().userId(userId).challengeDate(LocalDate.now(BR))
                .startedAt(Instant.now()).total(1).build()));
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(
            question(q1, UUID.randomUUID(), UUID.randomUUID())));

        DailyChallengeResponse r = service.getToday("ana@x.com", true);

        assertThat(r.status()).isEqualTo("IN_PROGRESS");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void getOrCreate_composesThreeHardTwoMedium_avoidingUsedQuestions() {
        // Acervo: 4 difíceis (h1 já usada antes) e 3 médias (m1 já usada antes).
        UUID h1 = UUID.randomUUID(), h2 = UUID.randomUUID(), h3 = UUID.randomUUID(), h4 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID(), m2 = UUID.randomUUID(), m3 = UUID.randomUUID();
        when(challengeRepository.findById(any())).thenReturn(Optional.empty()); // gera o bloco do dia
        when(challengeRepository.findAllUsedQuestionIds()).thenReturn(List.of(h1, m1));
        when(questionRepository.findPublishedSingleChoiceIdsByDifficulty("HARD"))
            .thenReturn(new ArrayList<>(List.of(h1, h2, h3, h4)));
        when(questionRepository.findPublishedSingleChoiceIdsByDifficulty("MEDIUM"))
            .thenReturn(new ArrayList<>(List.of(m1, m2, m3)));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.empty());
        var saved = org.mockito.ArgumentCaptor.forClass(DailyChallenge.class);
        when(challengeRepository.save(saved.capture())).thenAnswer(i -> i.getArgument(0));
        // questões carregadas para exibição (não importa o conteúdo aqui)
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of());

        service.getToday("ana@x.com");

        List<UUID> block = saved.getAllValues().stream()
            .filter(c -> !c.getQuestionIds().isEmpty()).findFirst().orElseThrow().getQuestionIds();
        assertThat(block).hasSize(5);
        // 3 difíceis + 2 médias, nenhuma das já usadas (h1/m1)
        assertThat(block).doesNotContain(h1, m1);
        assertThat(block).filteredOn(id -> List.of(h2, h3, h4).contains(id)).hasSize(3);
        assertThat(block).filteredOn(id -> List.of(m2, m3).contains(id)).hasSize(2);
    }

    @Test
    void getToday_finished_returnsResultWithRank() {
        DailyChallengeAttempt att = DailyChallengeAttempt.builder()
            .userId(userId).challengeDate(LocalDate.now(BR)).finishedAt(Instant.now())
            .correctCount(3).total(5).score(30L).build();
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(UUID.randomUUID()))));
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.of(att));
        when(attemptRepository.countByChallengeDateAndFinishedAtIsNotNullAndScoreGreaterThan(any(), eq(30L)))
            .thenReturn(2L);

        DailyChallengeResponse r = service.getToday("ana@x.com");

        assertThat(r.status()).isEqualTo("FINISHED");
        assertThat(r.result().correctCount()).isEqualTo(3);
        assertThat(r.result().rank()).isEqualTo(3); // 2 acima + 1
    }

    @Test
    void submit_scoresPrecisionAndVelocity_recordsRankingAndStreak() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID(), co2 = UUID.randomUUID(), wo2 = UUID.randomUUID();
        DailyChallengeAttempt att = DailyChallengeAttempt.builder()
            .userId(userId).challengeDate(LocalDate.now(BR)).startedAt(Instant.now().minusSeconds(30)).build();
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.of(att));
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(q1, q2))));
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(
            question(q1, co1, wo1), question(q2, co2, wo2)));
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(attemptRepository.countByChallengeDateAndFinishedAtIsNotNullAndScoreGreaterThan(any(), anyLong()))
            .thenReturn(0L);

        SubmitDailyChallengeRequest req = new SubmitDailyChallengeRequest(List.of(
            new SubmitDailyChallengeRequest.Answer(q1.toString(), co1.toString()), // acerto
            new SubmitDailyChallengeRequest.Answer(q2.toString(), wo2.toString())  // erro
        ));

        DailyChallengeResponse r = service.submit("ana@x.com", req);

        assertThat(r.status()).isEqualTo("FINISHED");
        assertThat(r.result().correctCount()).isEqualTo(1);
        assertThat(r.result().total()).isEqualTo(2);
        // 1 acerto → 10 pontos (0..50); a velocidade não entra no número.
        assertThat(r.result().score()).isEqualTo(10L);
        verify(rankingService).record(eq(RankingBoards.DAILY_CHALLENGE), eq(RankingPeriod.DAILY),
            eq(userId), eq(10L), anyLong(), eq(RankingService.Mode.MAX));
        verify(xpService).updateStreak(eq(user), any(UserProgress.class));
        verify(attemptRepository).save(att);
    }

    @Test
    void review_returnsGabaritoAndUserSelection() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        // Concluído tendo marcado a alternativa ERRADA (wo1) na q1.
        DailyChallengeAttempt att = DailyChallengeAttempt.builder()
            .userId(userId).challengeDate(LocalDate.now(BR)).finishedAt(Instant.now())
            .selectedAnswers(q1 + ":" + wo1).build();
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.of(att));
        when(challengeRepository.findById(any())).thenReturn(Optional.of(challenge(List.of(q1))));
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(question(q1, co1, wo1)));

        DailyChallengeReviewResponse r = service.review("ana@x.com");

        assertThat(r.questions()).hasSize(1);
        var item = r.questions().get(0);
        assertThat(item.correct()).isFalse();
        assertThat(item.selectedOptionId()).isEqualTo(wo1.toString());
        assertThat(item.options().stream().filter(DailyChallengeReviewResponse.Option::correct)
            .findFirst().orElseThrow().id()).isEqualTo(co1.toString());
        assertThat(item.options().stream().filter(DailyChallengeReviewResponse.Option::selected)
            .findFirst().orElseThrow().id()).isEqualTo(wo1.toString());
    }

    @Test
    void review_notFinished_isBadRequest() {
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.review("ana@x.com")).isInstanceOf(BusinessException.class);
    }

    @Test
    void submit_alreadyFinished_isBadRequest() {
        DailyChallengeAttempt att = DailyChallengeAttempt.builder()
            .userId(userId).challengeDate(LocalDate.now(BR)).finishedAt(Instant.now()).build();
        when(attemptRepository.findByUserIdAndChallengeDate(eq(userId), any())).thenReturn(Optional.of(att));

        assertThatThrownBy(() -> service.submit("ana@x.com",
            new SubmitDailyChallengeRequest(List.of())))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("já concluiu");
    }
}
