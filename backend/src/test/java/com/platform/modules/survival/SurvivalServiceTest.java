package com.platform.modules.survival;

import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.modules.survival.dto.SubmitSurvivalAnswerRequest;
import com.platform.modules.survival.dto.SurvivalAnswerResponse;
import com.platform.modules.survival.dto.SurvivalStateResponse;
import com.platform.modules.survival.entity.SurvivalRun;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.hearts.HeartsStatus;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurvivalServiceTest {

    @Mock UserRepository userRepository;
    @Mock QuestionRepository questionRepository;
    @Mock SurvivalRunRepository runRepository;
    @Mock RankingService rankingService;
    @Mock HeartsService heartsService;
    @Mock UserProgressRepository userProgressRepository;
    @Mock ExamRepository examRepository;
    @Mock ChallengeProgressService challengeProgressService;

    private SurvivalService service;
    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        var reviewService = org.mockito.Mockito.mock(com.platform.modules.review.ReviewService.class);
        service = new SurvivalService(userRepository, questionRepository, runRepository, rankingService,
            heartsService, userProgressRepository, examRepository, challengeProgressService, reviewService,
            org.mockito.Mockito.mock(com.platform.shared.service.StudyStreakService.class));
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        // Corações: com saldo (não bloqueado) para o gate de início não barrar os testes existentes.
        lenient().when(heartsService.status(any(), any())).thenReturn(new HeartsStatus(5, 5, false, null, 0L, false));
        // save() atribui id como o Hibernate faz ao persistir.
        lenient().when(runRepository.save(any(SurvivalRun.class))).thenAnswer(inv -> {
            SurvivalRun r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
    }

    private Question question(UUID id, UUID correctOpt, UUID wrongOpt) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setStatement("Enunciado?");
        q.setSubject("Matemática");
        q.setDifficulty("EASY");
        QuestionOption c = new QuestionOption();
        c.setAnswerId(correctOpt); c.setCorrect(true); c.setStatement("certa"); c.setPosition(0); c.setLabel("A");
        QuestionOption w = new QuestionOption();
        w.setAnswerId(wrongOpt); w.setCorrect(false); w.setStatement("errada"); w.setPosition(1); w.setLabel("B");
        q.setOptions(List.of(c, w));
        return q;
    }

    @Test
    void start_newRun_servesFirstQuestion() {
        UUID q1 = UUID.randomUUID();
        when(runRepository.findFirstByUserIdAndStatusOrderByStartedAtDesc(userId, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(questionRepository.findPublishedSingleChoiceIdsByDifficulty("EASY")).thenReturn(List.of(q1));
        when(questionRepository.findWithOptionsById(q1))
            .thenReturn(Optional.of(question(q1, UUID.randomUUID(), UUID.randomUUID())));

        SurvivalStateResponse r = service.start("ana@x.com");

        assertThat(r.streak()).isZero();
        assertThat(r.question().id()).isEqualTo(q1.toString());
        assertThat(r.question().options()).hasSize(2);
        verify(runRepository).save(any(SurvivalRun.class));
    }

    @Test
    void start_resumesInProgressRun() {
        UUID q1 = UUID.randomUUID();
        SurvivalRun run = SurvivalRun.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").streak(2).currentQuestionId(q1).seenQuestionIds(q1.toString()).build();
        when(runRepository.findFirstByUserIdAndStatusOrderByStartedAtDesc(userId, "IN_PROGRESS"))
            .thenReturn(Optional.of(run));
        when(questionRepository.findWithOptionsById(q1))
            .thenReturn(Optional.of(question(q1, UUID.randomUUID(), UUID.randomUUID())));

        SurvivalStateResponse r = service.start("ana@x.com");

        assertThat(r.streak()).isEqualTo(2);
        assertThat(r.question().id()).isEqualTo(q1.toString());
        verify(runRepository, never()).save(any()); // retomada não recria
    }

    @Test
    void answer_correct_advancesStreakAndServesNext() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        SurvivalRun run = SurvivalRun.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").streak(0).currentQuestionId(q1).seenQuestionIds(q1.toString()).build();
        when(runRepository.findById(run.getId())).thenReturn(Optional.of(run));
        when(questionRepository.findWithOptionsById(q1)).thenReturn(Optional.of(question(q1, co1, wo1)));
        when(questionRepository.findPublishedSingleChoiceIdsByDifficulty("EASY")).thenReturn(List.of(q1, q2));
        when(questionRepository.findWithOptionsById(q2))
            .thenReturn(Optional.of(question(q2, UUID.randomUUID(), UUID.randomUUID())));

        SurvivalAnswerResponse r = service.answer("ana@x.com",
            new SubmitSurvivalAnswerRequest(run.getId().toString(), co1.toString()));

        assertThat(r.correct()).isTrue();
        assertThat(r.gameOver()).isFalse();
        assertThat(r.streak()).isEqualTo(1);
        assertThat(r.nextQuestion().id()).isEqualTo(q2.toString()); // não repete q1
        assertThat(run.getStreak()).isEqualTo(1);
    }

    @Test
    void answer_wrong_endsRunAndRecordsRanking() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        SurvivalRun run = SurvivalRun.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").streak(3).currentQuestionId(q1).seenQuestionIds(q1.toString()).build();
        when(runRepository.findById(run.getId())).thenReturn(Optional.of(run));
        when(questionRepository.findWithOptionsById(q1)).thenReturn(Optional.of(question(q1, co1, wo1)));
        when(rankingService.rankOf(RankingBoards.SURVIVAL, RankingPeriod.WEEKLY, userId)).thenReturn(5);

        SurvivalAnswerResponse r = service.answer("ana@x.com",
            new SubmitSurvivalAnswerRequest(run.getId().toString(), wo1.toString()));

        assertThat(r.correct()).isFalse();
        assertThat(r.gameOver()).isTrue();
        assertThat(r.streak()).isEqualTo(3);       // ofensiva final (a errada não conta)
        assertThat(r.rank()).isEqualTo(5);
        assertThat(r.correctOptionId()).isEqualTo(co1.toString());
        assertThat(run.getStatus()).isEqualTo("FINISHED");
        verify(rankingService).record(eq(RankingBoards.SURVIVAL), eq(RankingPeriod.WEEKLY),
            eq(userId), eq(3L), eq(0L), eq(RankingService.Mode.MAX));
    }

    @Test
    void answer_notOwner_isForbidden() {
        UUID q1 = UUID.randomUUID();
        SurvivalRun run = SurvivalRun.builder().id(UUID.randomUUID()).userId(UUID.randomUUID())
            .status("IN_PROGRESS").currentQuestionId(q1).build();
        when(runRepository.findById(run.getId())).thenReturn(Optional.of(run));

        assertThatThrownBy(() -> service.answer("ana@x.com",
            new SubmitSurvivalAnswerRequest(run.getId().toString(), UUID.randomUUID().toString())))
            .isInstanceOf(BusinessException.class);
        verify(rankingService, never()).record(any(), any(), any(), org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.anyLong(), any());
    }
}
