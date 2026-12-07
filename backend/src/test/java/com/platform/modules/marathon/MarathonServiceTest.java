package com.platform.modules.marathon;

import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.marathon.dto.MarathonAnswerResponse;
import com.platform.modules.marathon.dto.MarathonStateResponse;
import com.platform.modules.marathon.dto.MarathonSummaryResponse;
import com.platform.modules.marathon.dto.SubmitMarathonAnswerRequest;
import com.platform.modules.marathon.entity.MarathonSession;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarathonServiceTest {

    @Mock UserRepository userRepository;
    @Mock QuestionRepository questionRepository;
    @Mock MarathonSessionRepository sessionRepository;
    @Mock RankingService rankingService;
    @Mock HeartsService heartsService;
    @Mock UserProgressRepository userProgressRepository;
    @Mock ExamRepository examRepository;
    @Mock ChallengeProgressService challengeProgressService;
    @Mock SettingsService settingsService;

    private MarathonService service;
    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        var reviewService = org.mockito.Mockito.mock(com.platform.modules.review.ReviewService.class);
        service = new MarathonService(userRepository, questionRepository, sessionRepository, rankingService,
            heartsService, userProgressRepository, examRepository, challengeProgressService, settingsService, reviewService,
            org.mockito.Mockito.mock(com.platform.shared.service.StudyStreakService.class));
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(sessionRepository.save(any(MarathonSession.class))).thenAnswer(inv -> {
            MarathonSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            return s;
        });
    }

    private Question question(UUID id, UUID correctOpt, UUID wrongOpt) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setStatement("Enunciado?");
        q.setSubject("História");
        q.setDifficulty("MEDIUM");
        QuestionOption c = new QuestionOption();
        c.setAnswerId(correctOpt); c.setCorrect(true); c.setStatement("certa"); c.setPosition(0); c.setLabel("A");
        QuestionOption w = new QuestionOption();
        w.setAnswerId(wrongOpt); w.setCorrect(false); w.setStatement("errada"); w.setPosition(1); w.setLabel("B");
        q.setOptions(List.of(c, w));
        return q;
    }

    @Test
    void start_newSession_servesFirstQuestion() {
        UUID q1 = UUID.randomUUID();
        when(sessionRepository.findFirstByUserIdAndStatusOrderByStartedAtDesc(userId, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(q1));
        when(questionRepository.findWithOptionsById(q1))
            .thenReturn(Optional.of(question(q1, UUID.randomUUID(), UUID.randomUUID())));

        MarathonStateResponse r = service.start("ana@x.com");

        assertThat(r.sessionPoints()).isZero();
        assertThat(r.combo()).isZero();
        assertThat(r.multiplier()).isEqualTo(1.0);
        assertThat(r.question().id()).isEqualTo(q1.toString());
        verify(sessionRepository).save(any(MarathonSession.class));
    }

    @Test
    void answer_correct_scoresBaseAndAccumulatesRanking() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        MarathonSession s = MarathonSession.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").combo(0).sessionPoints(0).currentQuestionId(q1)
            .seenQuestionIds(q1.toString()).build();
        when(sessionRepository.findById(s.getId())).thenReturn(Optional.of(s));
        when(questionRepository.findWithOptionsById(q1)).thenReturn(Optional.of(question(q1, co1, wo1)));
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(q1, q2));
        when(questionRepository.findWithOptionsById(q2))
            .thenReturn(Optional.of(question(q2, UUID.randomUUID(), UUID.randomUUID())));

        MarathonAnswerResponse r = service.answer("ana@x.com",
            new SubmitMarathonAnswerRequest(s.getId().toString(), co1.toString()));

        assertThat(r.correct()).isTrue();
        assertThat(r.combo()).isEqualTo(1);
        assertThat(r.pointsGained()).isEqualTo(10L); // base 10 × 1.0
        assertThat(r.sessionPoints()).isEqualTo(10L);
        assertThat(r.nextQuestion().id()).isEqualTo(q2.toString());
        verify(rankingService).record(eq(RankingBoards.MARATHON), eq(RankingPeriod.WEEKLY),
            eq(userId), eq(10L), eq(0L), eq(RankingService.Mode.ADD));
    }

    @Test
    void answer_comboReachesMultiplierTier() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        // combo 4 → acerto leva a 5 → multiplicador 1.5 → 15 pontos.
        MarathonSession s = MarathonSession.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").combo(4).sessionPoints(100).currentQuestionId(q1)
            .seenQuestionIds(q1.toString()).build();
        when(sessionRepository.findById(s.getId())).thenReturn(Optional.of(s));
        when(questionRepository.findWithOptionsById(q1)).thenReturn(Optional.of(question(q1, co1, wo1)));
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(q1, q2));
        when(questionRepository.findWithOptionsById(q2))
            .thenReturn(Optional.of(question(q2, UUID.randomUUID(), UUID.randomUUID())));

        MarathonAnswerResponse r = service.answer("ana@x.com",
            new SubmitMarathonAnswerRequest(s.getId().toString(), co1.toString()));

        assertThat(r.combo()).isEqualTo(5);
        assertThat(r.multiplier()).isEqualTo(1.5);
        assertThat(r.pointsGained()).isEqualTo(15L);
        assertThat(r.sessionPoints()).isEqualTo(115L);
    }

    @Test
    void answer_wrong_resetsComboButContinues() {
        UUID q1 = UUID.randomUUID(), co1 = UUID.randomUUID(), wo1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        MarathonSession s = MarathonSession.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").combo(4).sessionPoints(50).currentQuestionId(q1)
            .seenQuestionIds(q1.toString()).build();
        when(sessionRepository.findById(s.getId())).thenReturn(Optional.of(s));
        when(questionRepository.findWithOptionsById(q1)).thenReturn(Optional.of(question(q1, co1, wo1)));
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(q1, q2));
        when(questionRepository.findWithOptionsById(q2))
            .thenReturn(Optional.of(question(q2, UUID.randomUUID(), UUID.randomUUID())));

        MarathonAnswerResponse r = service.answer("ana@x.com",
            new SubmitMarathonAnswerRequest(s.getId().toString(), wo1.toString()));

        assertThat(r.correct()).isFalse();
        assertThat(r.combo()).isZero();            // combo perdido
        assertThat(r.pointsGained()).isZero();
        assertThat(r.sessionPoints()).isEqualTo(50L); // não muda
        assertThat(r.nextQuestion().id()).isEqualTo(q2.toString()); // segue jogando
        verify(rankingService, never()).record(any(), any(), any(), anyLong(), anyLong(), any());
    }

    @Test
    void end_marksEndedAndReturnsRank() {
        MarathonSession s = MarathonSession.builder().id(UUID.randomUUID()).userId(userId)
            .status("IN_PROGRESS").sessionPoints(120).totalCorrect(9).totalAnswered(12).build();
        when(sessionRepository.findFirstByUserIdAndStatusOrderByStartedAtDesc(userId, "IN_PROGRESS"))
            .thenReturn(Optional.of(s));
        when(rankingService.rankOf(RankingBoards.MARATHON, RankingPeriod.WEEKLY, userId)).thenReturn(3);

        MarathonSummaryResponse r = service.end("ana@x.com");

        assertThat(r.sessionPoints()).isEqualTo(120L);
        assertThat(r.totalCorrect()).isEqualTo(9);
        assertThat(r.totalAnswered()).isEqualTo(12);
        assertThat(r.rank()).isEqualTo(3);
        assertThat(s.getStatus()).isEqualTo("ENDED");
    }

    @Test
    void answer_notOwner_isForbidden() {
        UUID q1 = UUID.randomUUID();
        MarathonSession s = MarathonSession.builder().id(UUID.randomUUID()).userId(UUID.randomUUID())
            .status("IN_PROGRESS").currentQuestionId(q1).build();
        when(sessionRepository.findById(s.getId())).thenReturn(Optional.of(s));

        assertThatThrownBy(() -> service.answer("ana@x.com",
            new SubmitMarathonAnswerRequest(s.getId().toString(), UUID.randomUUID().toString())))
            .isInstanceOf(BusinessException.class);
    }
}
