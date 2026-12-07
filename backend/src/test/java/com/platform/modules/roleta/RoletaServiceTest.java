package com.platform.modules.roleta;

import com.platform.config.RoletaConfig;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.QuestionOptionRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.dto.FinishRoletaSessionResponse;
import com.platform.modules.roleta.dto.StartSessionRequest;
import com.platform.modules.roleta.dto.StartSessionResponse;
import com.platform.modules.roleta.dto.SubmitRoletaAnswerRequest;
import com.platform.modules.roleta.dto.SubmitRoletaAnswerResponse;
import com.platform.modules.roleta.entity.RoletaSession;
import com.platform.modules.roleta.entity.RoletaSessionAnswer;
import com.platform.modules.roleta.entity.RoletaTrilha;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.coins.CoinService;
import com.platform.shared.coins.CoinTransactionRepository;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.hearts.HeartsStatus;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.AchievementEngine;
import com.platform.shared.service.TrailService;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoletaServiceTest {

    @Mock RoletaSessionRepository sessionRepository;
    @Mock RoletaSessionAnswerRepository answerRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock com.platform.modules.exams.repository.ExamRepository examRepository;
    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock XpService xpService;
    @Mock TrailService trailService;
    @Mock SettingsService settingsService;
    @Mock CoinTransactionRepository coinTransactionRepository;
    @Mock HeartsService heartsService;
    @Mock AchievementEngine achievementEngine;
    @Mock com.platform.modules.profile.UserPreferencesRepository userPreferencesRepository;
    @Mock com.platform.modules.roleta.repository.RoletaTrilhaRepository roletaTrilhaRepository;
    @Mock com.platform.modules.roleta.repository.RoletaSubjectOverrideRepository subjectOverrideRepository;
    @Mock com.platform.modules.challenges.ChallengeProgressService challengeProgressService;
    @Mock com.platform.modules.powerup.PowerUpService powerUpService;

    private RoletaConfig roletaConfig;
    private RoletaService roletaService;

    private final UUID userId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final String trilha = "Matemática";
    private User user;

    @BeforeEach
    void setUp() {
        roletaConfig = new RoletaConfig(); // defaults: livesGate=false, maxLives=5, adaptTrigger=3
        // CoinService real (repo mockado) para que os créditos realmente mutem o saldo do progress.
        CoinService coinService = new CoinService(coinTransactionRepository);
        var reviewService = org.mockito.Mockito.mock(com.platform.modules.review.ReviewService.class);
        roletaService = new RoletaService(roletaConfig, sessionRepository, answerRepository,
            questionRepository, questionOptionRepository, examRepository, userRepository, userProgressRepository,
            xpService, trailService, coinService, settingsService, heartsService, achievementEngine,
            userPreferencesRepository, roletaTrilhaRepository, subjectOverrideRepository, challengeProgressService,
            reviewService, powerUpService, org.mockito.Mockito.mock(com.platform.shared.service.StudyStreakService.class));

        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        // getInt devolve o default passado (ex.: moedas por acerto = 4).
        lenient().when(settingsService.getInt(anyString(), anyInt())).thenAnswer(inv -> inv.getArgument(1));
        // Corações: por padrão cheios (5/5) ao consultar; erro consome 1.
        lenient().when(heartsService.status(any(), any()))
            .thenReturn(new HeartsStatus(5, 5, false, null, 0, false));
        lenient().when(heartsService.consumeOnWrong(any(), any()))
            .thenReturn(new HeartsStatus(4, 5, false, null, 0, false));
        // A trilha "Matemática" é jogável por padrão (listagem com 10 questões publicadas) e as
        // questões são de prova PUBLICADA do ENEM — pertencem à trilha da sessão.
        lenient().when(questionRepository.findDistinctSubjects()).thenReturn(List.of(trilha));
        lenient().when(questionRepository.countBySubject(trilha)).thenReturn(10L);
        lenient().when(questionRepository.findDistinctExamTypesBySubject(trilha)).thenReturn(List.of("ENEM"));
        lenient().when(questionRepository.findExamStatusAndTypeByQuestionId(any()))
            .thenReturn(java.util.Collections.singletonList(new Object[]{"PUBLISHED", "ENEM"}));
        // Gamificação da Trilha: por padrão o acerto não sobe de nível (sem power-up).
        lenient().when(powerUpService.onCorrectAnswer(any(), any(), anyString(), anyBoolean()))
            .thenReturn(new com.platform.modules.powerup.PowerUpService.LevelUpOutcome(
                new com.platform.modules.powerup.dto.TrilhaProgressDto(1, 1, 5, false, 1), null));
        lenient().when(powerUpService.currentTrilhaProgress(any(), anyString(), anyInt()))
            .thenReturn(new com.platform.modules.powerup.dto.TrilhaProgressDto(1, 0, 5, false, 1));
    }

    private RoletaSession session(UUID ownerId, String status, int diff, int consecutivos) {
        return RoletaSession.builder()
            .id(sessionId).userId(ownerId).trilhaId(trilha)
            .status(status).diff(diff).consecutivos(consecutivos)
            .livesRemaining(5)
            .build();
    }

    private Question questionWithOptions(UUID questionId, UUID correctOptionId, UUID wrongOptionId, String difficulty) {
        Question q = new Question();
        q.setQuestionId(questionId);
        q.setQuestionCode("Q1");
        q.setStatement("Enunciado");
        q.setSubject(trilha);
        q.setDifficulty(difficulty);
        QuestionOption correct = new QuestionOption();
        correct.setAnswerId(correctOptionId);
        correct.setStatement("Certa");
        correct.setCorrect(true);
        correct.setPosition(0);
        QuestionOption wrong = new QuestionOption();
        wrong.setAnswerId(wrongOptionId);
        wrong.setStatement("Errada");
        wrong.setCorrect(false);
        wrong.setPosition(1);
        q.getOptions().add(correct);
        q.getOptions().add(wrong);
        return q;
    }

    private SubmitRoletaAnswerResponse submit(RoletaSession session, boolean answerCorrectly, String difficulty) {
        UUID questionId = UUID.randomUUID();
        UUID correctOptionId = UUID.randomUUID();
        UUID wrongOptionId = UUID.randomUUID();
        Question q = questionWithOptions(questionId, correctOptionId, wrongOptionId, difficulty);
        UUID selected = answerCorrectly ? correctOptionId : wrongOptionId;

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));

        return roletaService.submitAnswer(sessionId.toString(),
            new SubmitRoletaAnswerRequest(questionId.toString(), selected.toString()), "ana@x.com");
    }

    // ---------- startSession ----------

    @Test
    void startSession_withoutActiveSession_createsNewOneWithMaxLives() {
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(sessionRepository.save(any(RoletaSession.class))).thenAnswer(inv -> {
            RoletaSession s = inv.getArgument(0);
            s.setId(sessionId);
            return s;
        });
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of());

        StartSessionResponse response =
            roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com");

        assertThat(response.sessionId()).isEqualTo(sessionId.toString());
        assertThat(response.status()).isEqualTo("IN_PROGRESS");
        assertThat(response.livesRemaining()).isEqualTo(5);
        assertThat(response.usedQuestionIds()).isEmpty();
        verify(sessionRepository).save(any(RoletaSession.class));
    }

    @Test
    void startSession_withActiveSession_resumesItWithUsedQuestionIds() {
        RoletaSession existing = session(userId, "IN_PROGRESS", 1, 2);
        existing.setSessionXp(40);
        UUID usedQuestion = UUID.randomUUID();
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.of(existing));
        when(answerRepository.findUsedQuestionIds(sessionId)).thenReturn(List.of(usedQuestion));

        StartSessionResponse response =
            roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com");

        assertThat(response.sessionId()).isEqualTo(sessionId.toString());
        assertThat(response.sessionXp()).isEqualTo(40);
        assertThat(response.diff()).isEqualTo(1);
        assertThat(response.usedQuestionIds()).containsExactly(usedQuestion.toString());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void startSession_afterCompletingTrilha_opensNewCycleWithNothingExcluded() {
        // Refazer trilha concluída: todas as questões já respondidas no ciclo → novo ciclo.
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(sessionRepository.save(any(RoletaSession.class))).thenAnswer(inv -> {
            RoletaSession s = inv.getArgument(0);
            s.setId(sessionId);
            return s;
        });
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
        when(questionRepository.countBySubject(trilha)).thenReturn(2L);

        StartSessionResponse response =
            roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com");

        assertThat(response.usedQuestionIds()).isEmpty();
        ArgumentCaptor<RoletaSession> saved = ArgumentCaptor.forClass(RoletaSession.class);
        verify(sessionRepository).save(saved.capture());
        assertThat(saved.getValue().isCycleStart()).isTrue();
    }

    @Test
    void startSession_partiallyDone_keepsExcludingAnsweredQuestions() {
        UUID done = UUID.randomUUID();
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(sessionRepository.save(any(RoletaSession.class))).thenAnswer(inv -> {
            RoletaSession s = inv.getArgument(0);
            s.setId(sessionId);
            return s;
        });
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of(done));
        when(questionRepository.countBySubject(trilha)).thenReturn(10L);

        StartSessionResponse response =
            roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com");

        assertThat(response.usedQuestionIds()).containsExactly(done.toString());
        ArgumentCaptor<RoletaSession> saved = ArgumentCaptor.forClass(RoletaSession.class);
        verify(sessionRepository).save(saved.capture());
        assertThat(saved.getValue().isCycleStart()).isFalse();
    }

    @Test
    void startSession_restart_opensNewCycleEvenIfNotCompleted() {
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(sessionRepository.save(any(RoletaSession.class))).thenAnswer(inv -> {
            RoletaSession s = inv.getArgument(0);
            s.setId(sessionId);
            return s;
        });
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of(UUID.randomUUID()));
        when(questionRepository.countBySubject(trilha)).thenReturn(10L);

        StartSessionResponse response =
            roletaService.startSession(new StartSessionRequest(trilha, true), "ana@x.com");

        assertThat(response.usedQuestionIds()).isEmpty();
        ArgumentCaptor<RoletaSession> saved = ArgumentCaptor.forClass(RoletaSession.class);
        verify(sessionRepository).save(saved.capture());
        assertThat(saved.getValue().isCycleStart()).isTrue();
    }

    @Test
    void submitAnswer_freeWithoutHearts_isRejectedWith402AndNothingIsSaved() {
        // Sair e reentrar na trilha com 0 corações não pode liberar mais uma questão.
        when(heartsService.status(any(), any()))
            .thenReturn(new HeartsStatus(0, 5, true, Instant.now().plusSeconds(600), 600, false));

        assertThatThrownBy(() -> submit(session(userId, "IN_PROGRESS", 0, 0), true, "EASY"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        verify(answerRepository, never()).save(any());
        verify(heartsService, never()).consumeOnWrong(any(), any());
    }

    // ---------- ownership ----------

    @Test
    void submitAnswer_onAnotherUsersSession_isForbidden() {
        when(sessionRepository.findById(sessionId))
            .thenReturn(Optional.of(session(UUID.randomUUID(), "IN_PROGRESS", 0, 0)));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
                "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(answerRepository, never()).save(any());
    }

    @Test
    void finishSession_onAnotherUsersSession_isForbidden() {
        when(sessionRepository.findById(sessionId))
            .thenReturn(Optional.of(session(UUID.randomUUID(), "IN_PROGRESS", 0, 0)));

        assertThatThrownBy(() -> roletaService.finishSession(sessionId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ---------- submitAnswer ----------

    @Test
    void submitAnswer_sessionNotInProgress_isRejected() {
        when(sessionRepository.findById(sessionId))
            .thenReturn(Optional.of(session(userId, "FINISHED", 0, 0)));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
                "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void submitAnswer_replayOfAlreadyAnsweredQuestion_isRejected() {
        // Antifraude: a mesma questão já respondida na sessão não pode ser reenviada (anti-farm).
        RoletaSession s = session(userId, "IN_PROGRESS", 0, 0);
        UUID qid = UUID.randomUUID();
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(s));
        when(answerRepository.existsBySessionIdAndQuestionId(any(), eq(qid))).thenReturn(true);

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(qid.toString(), UUID.randomUUID().toString()), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(answerRepository, never()).save(any());
    }

    @Test
    void submitAnswer_optionNotBelongingToQuestion_isRejected() {
        // A alternativa enviada deve pertencer à questão (não aceitar id de opção de outra questão).
        RoletaSession s = session(userId, "IN_PROGRESS", 0, 0);
        UUID qid = UUID.randomUUID();
        Question q = questionWithOptions(qid, UUID.randomUUID(), UUID.randomUUID(), "EASY");
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(s));
        when(questionRepository.findWithOptionsById(qid)).thenReturn(Optional.of(q));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(qid.toString(), UUID.randomUUID().toString()), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void submitAnswer_correctAtDiff0_earns10XpAndReturnsCorrectOptionId() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 0);

        SubmitRoletaAnswerResponse response = submit(session, true, "EASY");

        assertThat(response.correct()).isTrue();
        assertThat(response.xpEarned()).isEqualTo(10);
        assertThat(response.streak()).isEqualTo(1);
        assertThat(response.sessionXp()).isEqualTo(10);
        assertThat(response.totalAnswered()).isEqualTo(1);
        assertThat(response.totalCorrect()).isEqualTo(1);
        assertThat(response.correctOptionId()).isNotNull();
        assertThat(response.diffLeveled()).isFalse();

        ArgumentCaptor<RoletaSessionAnswer> captor = ArgumentCaptor.forClass(RoletaSessionAnswer.class);
        verify(answerRepository).save(captor.capture());
        assertThat(captor.getValue().isCorrect()).isTrue();
        assertThat(captor.getValue().getXpEarned()).isEqualTo(10);
    }

    @Test
    void submitAnswer_secondConsecutiveCorrect_earnsStreakBonus() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 1);

        SubmitRoletaAnswerResponse response = submit(session, true, "EASY");

        // base 10 + bônus (2-1)*5 = 15
        assertThat(response.xpEarned()).isEqualTo(15);
        assertThat(response.streak()).isEqualTo(2);
    }

    @Test
    void submitAnswer_reachingAdaptTrigger_levelsUpDifficultyAndResetsStreak() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 2); // próximo acerto = 3º seguido

        SubmitRoletaAnswerResponse response = submit(session, true, "EASY");

        assertThat(response.diffLeveled()).isTrue();
        assertThat(response.newDiff()).isEqualTo(1);
        assertThat(response.streak()).isZero(); // consecutivos zera ao subir de nível
        assertThat(response.xpEarned()).isEqualTo(10 + 10); // base 10 + bônus (3-1)*5
    }

    @Test
    void submitAnswer_atDiff2_earns30BaseXp() {
        RoletaSession session = session(userId, "IN_PROGRESS", 2, 0);

        SubmitRoletaAnswerResponse response = submit(session, true, "HARD");

        assertThat(response.xpEarned()).isEqualTo(30);
    }

    @Test
    void submitAnswer_wrong_consumesOneHeartForFree() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 2);
        when(heartsService.consumeOnWrong(any(), any()))
            .thenReturn(new HeartsStatus(4, 5, false, null, 0, false));

        SubmitRoletaAnswerResponse response = submit(session, false, "EASY");

        assertThat(response.correct()).isFalse();
        assertThat(response.xpEarned()).isZero();
        assertThat(response.streak()).isZero();
        assertThat(response.livesRemaining()).isEqualTo(4); // perdeu 1 coração
        assertThat(response.livesBlocked()).isFalse();
        assertThat(response.correctOptionId()).isNotNull(); // revela gabarito após responder
        verify(heartsService).consumeOnWrong(eq(userId), any());
    }

    @Test
    void submitAnswer_wrongDepletingHearts_blocksAndExposesResetCountdown() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 0);
        Instant resetAt = Instant.now().plusSeconds(18000);
        when(heartsService.consumeOnWrong(any(), any()))
            .thenReturn(new HeartsStatus(0, 5, true, resetAt, 18000, false));

        SubmitRoletaAnswerResponse response = submit(session, false, "EASY");

        assertThat(response.livesRemaining()).isZero();
        assertThat(response.livesBlocked()).isTrue();
        assertThat(response.secondsToReset()).isEqualTo(18000);
        assertThat(response.heartsResetAt()).isNotNull();
    }

    // ---------- buyHearts ----------

    @Test
    void buyHearts_pack_debitsCoinsAndCreditsHearts() {
        UserProgress progress = UserProgress.builder().user(user).coins(300).lives(0).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(heartsService.buyPackSize()).thenReturn(5);
        when(heartsService.buyPackCost()).thenReturn(200);
        when(heartsService.addPurchased(eq(userId), eq(progress), eq(5)))
            .thenReturn(new HeartsStatus(5, 5, false, null, 0, false));

        var response = roletaService.buyHearts("ana@x.com", "pack");

        assertThat(response.lives()).isEqualTo(5);
        assertThat(response.blocked()).isFalse();
        assertThat(progress.getCoins()).isEqualTo(100); // 300 − 200
        verify(coinTransactionRepository).save(any());
        verify(heartsService).addPurchased(userId, progress, 5);
    }

    @Test
    void buyHearts_single_debitsSingleCost() {
        UserProgress progress = UserProgress.builder().user(user).coins(60).lives(0).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(heartsService.buySingleCost()).thenReturn(50);
        when(heartsService.addPurchased(eq(userId), eq(progress), eq(1)))
            .thenReturn(new HeartsStatus(1, 5, false, null, 0, false));

        var response = roletaService.buyHearts("ana@x.com", "single");

        assertThat(response.lives()).isEqualTo(1);
        assertThat(progress.getCoins()).isEqualTo(10); // 60 − 50
    }

    @Test
    void buyHearts_insufficientCoins_isPaymentRequired() {
        UserProgress progress = UserProgress.builder().user(user).coins(30).lives(0).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(heartsService.buySingleCost()).thenReturn(50);

        assertThatThrownBy(() -> roletaService.buyHearts("ana@x.com", "single"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.PAYMENT_REQUIRED);

        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
    }

    @Test
    void buyHearts_premium_isRejected() {
        UserProgress progress = UserProgress.builder().user(user).coins(300).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(heartsService.status(userId, progress))
            .thenReturn(new HeartsStatus(5, 5, false, null, 0, true)); // premium

        assertThatThrownBy(() -> roletaService.buyHearts("ana@x.com", "pack"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(coinTransactionRepository, never()).save(any());
    }

    @Test
    void buyHearts_invalidPack_isRejected() {
        UserProgress progress = UserProgress.builder().user(user).coins(300).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));

        assertThatThrownBy(() -> roletaService.buyHearts("ana@x.com", "mega"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---------- finish / abandon ----------

    @Test
    void finishSession_finalizesAndReturnsSummary_semRecreditar() {
        RoletaSession session = session(userId, "IN_PROGRESS", 1, 0);
        session.setSessionXp(120);
        session.setSessionCoins(20); // #4: já creditados a cada acerto durante a partida
        session.setTotalAnswered(10);
        session.setTotalCorrect(5);
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        UserProgress progress = UserProgress.builder().user(user).coins(30).build(); // já reflete os créditos
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(answerRepository.findBySessionId(sessionId)).thenReturn(List.of(
            RoletaSessionAnswer.builder().sessionId(sessionId).questionId(UUID.randomUUID())
                .selectedOptionId(UUID.randomUUID()).correct(true).difficulty("EASY").build(),
            RoletaSessionAnswer.builder().sessionId(sessionId).questionId(UUID.randomUUID())
                .selectedOptionId(UUID.randomUUID()).correct(false).difficulty("MEDIUM").build()
        ));
        when(trailService.advance(user)).thenReturn(true);

        FinishRoletaSessionResponse response =
            roletaService.finishSession(sessionId.toString(), "ana@x.com");

        assertThat(response.status()).isEqualTo("FINISHED");
        assertThat(response.abandoned()).isFalse();
        assertThat(response.trailAdvanced()).isTrue();
        assertThat(response.sessionCoins()).isEqualTo(20); // total acumulado na sessão
        assertThat(response.sessionXp()).isEqualTo(120);
        assertThat(response.accuracyPercent()).isEqualTo(50.0);
        assertThat(response.diffStats())
            .extracting(FinishRoletaSessionResponse.DiffStat::difficulty,
                        FinishRoletaSessionResponse.DiffStat::answered,
                        FinishRoletaSessionResponse.DiffStat::correct)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("EASY", 1, 1),
                org.assertj.core.groups.Tuple.tuple("MEDIUM", 1, 0));

        // finish NÃO re-credita: moedas/XP foram creditados por acerto (#4).
        assertThat(progress.getCoins()).isEqualTo(30);
        assertThat(session.getStatus()).isEqualTo("FINISHED");
        assertThat(session.getFinishedAt()).isNotNull();
        verify(xpService, never()).credit(any(), anyInt(), eq("roleta_session"));
        verify(xpService).updateStreak(user, progress);
        verify(trailService).advance(user);
    }

    @Test
    void finishSession_alreadyFinished_isRejected() {
        when(sessionRepository.findById(sessionId))
            .thenReturn(Optional.of(session(userId, "FINISHED", 0, 0)));

        assertThatThrownBy(() -> roletaService.finishSession(sessionId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(xpService, never()).credit(any(), anyInt(), any());
    }

    @Test
    void abandonSession_marksAbandoned_semRecreditar() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 0);
        session.setSessionXp(30);
        session.setSessionCoins(8); // já creditados a cada acerto (#4)
        session.setTotalAnswered(3);
        session.setTotalCorrect(2);
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        UserProgress progress = UserProgress.builder().user(user).coins(8).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(answerRepository.findBySessionId(sessionId)).thenReturn(List.of());

        FinishRoletaSessionResponse response =
            roletaService.abandonSession(sessionId.toString(), "ana@x.com");

        assertThat(response.abandoned()).isTrue();
        assertThat(response.trailAdvanced()).isFalse();
        assertThat(response.sessionCoins()).isEqualTo(8); // total acumulado
        assertThat(progress.getCoins()).isEqualTo(8); // inalterado no finish
        assertThat(session.isAbandoned()).isTrue();
        verify(xpService, never()).credit(any(), anyInt(), eq("roleta_session"));
        verify(trailService, never()).advance(any());
    }

    // ---------- trilhas / questões ----------

    @Test
    void getTrilhas_computesProgressAndLocksTrilhasAboveXpThreshold() {
        // XP do usuário = 0 (sem progresso) → trilha 0 (limiar 0 XP) liberada; trilha 1
        // (limiar = 1 × 100 XP) travada. O limiar por posição vem do app_settings (default 100).
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Matemática", "Física"));
        when(questionRepository.countBySubject("Matemática")).thenReturn(10L);
        when(questionRepository.countBySubject("Física")).thenReturn(4L);
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, "Matemática")).thenReturn(5L);
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, "Física")).thenReturn(0L);
        when(questionRepository.findDistinctExamTypesBySubject("Matemática")).thenReturn(List.of("ENEM"));
        when(questionRepository.findDistinctExamTypesBySubject("Física")).thenReturn(List.of("ENEM", "FUVEST"));
        when(questionRepository.countDifficultiesBySubject("Matemática")).thenReturn(List.<Object[]>of(
            new Object[]{"EASY", 3L}, new Object[]{"HARD", 7L}));
        when(questionRepository.countDifficultiesBySubject("Física")).thenReturn(List.<Object[]>of(
            new Object[]{null, 4L})); // dificuldade nula cai em MEDIUM
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(eq(userId), any(), eq("IN_PROGRESS")))
            .thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        assertThat(trilhas).hasSize(2);
        assertThat(trilhas.get(0).id()).isEqualTo("Matemática");
        assertThat(trilhas.get(0).progressPercent()).isEqualTo(50.0);
        assertThat(trilhas.get(0).locked()).isFalse();  // limiar 0 XP → sempre liberada
        assertThat(trilhas.get(0).unlockXp()).isZero();
        assertThat(trilhas.get(1).locked()).isTrue();   // limiar 100 XP, usuário tem 0
        assertThat(trilhas.get(1).unlockXp()).isEqualTo(100);
        assertThat(trilhas.get(1).xpToUnlock()).isEqualTo(100);

        // Filtro "Prova": famílias por trilha
        assertThat(trilhas.get(0).examTypes()).containsExactly("ENEM");
        assertThat(trilhas.get(1).examTypes()).containsExactly("ENEM", "FUVEST");

        // Filtro "Dificuldade": contagem por nível (null → MEDIUM)
        assertThat(trilhas.get(0).easyCount()).isEqualTo(3L);
        assertThat(trilhas.get(0).mediumCount()).isZero();
        assertThat(trilhas.get(0).hardCount()).isEqualTo(7L);
        assertThat(trilhas.get(1).mediumCount()).isEqualTo(4L);
    }

    @Test
    void getTrilhas_incluiTrilhaInfinitaPorTipoDeProva() {
        // Sem trilhas por disciplina; só as infinitas por tipo de prova (todas as matérias/dificuldades).
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of());
        when(questionRepository.findDistinctExamTypes()).thenReturn(List.of("ENEM"));
        when(questionRepository.countByExamType("ENEM")).thenReturn(42L);
        when(questionRepository.countDifficultiesByExamType("ENEM")).thenReturn(List.<Object[]>of(
            new Object[]{"EASY", 10L}, new Object[]{"MEDIUM", 20L}, new Object[]{"HARD", 12L}));
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, "infinita:ENEM")).thenReturn(21L);
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(eq(userId), any(), eq("IN_PROGRESS")))
            .thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        assertThat(trilhas).hasSize(1);
        var inf = trilhas.get(0);
        assertThat(inf.id()).isEqualTo("infinita:ENEM");
        assertThat(inf.infinite()).isTrue();
        assertThat(inf.name()).isEqualTo("Trilha Infinita");
        assertThat(inf.emoji()).isEqualTo("∞");
        assertThat(inf.questionCount()).isEqualTo(42L);
        assertThat(inf.locked()).isFalse();          // sempre liberada (fora do gate de XP)
        assertThat(inf.unlockXp()).isZero();
        assertThat(inf.examTypes()).containsExactly("ENEM");
        assertThat(inf.easyCount()).isEqualTo(10L);
        assertThat(inf.mediumCount()).isEqualTo(20L);
        assertThat(inf.hardCount()).isEqualTo(12L);
        assertThat(inf.progressPercent()).isEqualTo(50.0);  // 21/42
    }

    @Test
    void getQuestionsForTrilha_infinita_serveQuestoesDoTipoDeProva() {
        Question q = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "MEDIUM");
        when(questionRepository.findByExamTypeWithOptions("ENEM")).thenReturn(List.of(q));

        var resp = roletaService.getQuestionsForTrilha("infinita:ENEM");

        assertThat(resp.questions()).hasSize(1);
        assertThat(resp.trilhaId()).isEqualTo("infinita:ENEM");
    }

    @Test
    void getTrilhas_skipsSubjectWithOnlyMultipleChoiceQuestions() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Matemática", "Redação"));
        when(questionRepository.countBySubject("Matemática")).thenReturn(8L);
        when(questionRepository.countBySubject("Redação")).thenReturn(0L); // só múltipla escolha → 0 únicas
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, "Matemática")).thenReturn(0L);
        when(questionRepository.findDistinctExamTypesBySubject("Matemática")).thenReturn(List.of("ENEM"));
        when(questionRepository.countDifficultiesBySubject("Matemática"))
            .thenReturn(List.<Object[]>of(new Object[]{"EASY", 8L}));
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(eq(userId), any(), eq("IN_PROGRESS")))
            .thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        assertThat(trilhas).hasSize(1);
        assertThat(trilhas.get(0).id()).isEqualTo("Matemática");
    }

    @Test
    void getTrilhas_isolaTrilhasDaSecaoDoUsuario() {
        // Usuário focado em OAB: só as trilhas da seção OAB aparecem; ENEM (Vestibular) some.
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(
            com.platform.modules.profile.UserPreferences.builder()
                .userId(userId).preferredExamType("OAB").build()));
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Matemática", "Direito"));
        when(questionRepository.countBySubject("Matemática")).thenReturn(10L);
        when(questionRepository.countBySubject("Direito")).thenReturn(8L);
        when(questionRepository.findDistinctExamTypesBySubject("Matemática")).thenReturn(List.of("ENEM"));
        when(questionRepository.findDistinctExamTypesBySubject("Direito")).thenReturn(List.of("OAB"));
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, "Direito")).thenReturn(0L);
        when(questionRepository.countDifficultiesBySubject("Direito"))
            .thenReturn(List.<Object[]>of(new Object[]{"MEDIUM", 8L}));
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(eq(userId), any(), eq("IN_PROGRESS")))
            .thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        // Só a trilha da seção OAB; a de ENEM (Vestibular) foi isolada/ocultada.
        assertThat(trilhas).hasSize(1);
        assertThat(trilhas.get(0).id()).isEqualTo("Direito");
        assertThat(trilhas.get(0).section()).isEqualTo("OAB");
        // Primeira trilha da seção começa liberada (posição 1 → limiar 0 XP), como jornada própria.
        assertThat(trilhas.get(0).unlockXp()).isZero();
        assertThat(trilhas.get(0).locked()).isFalse();
    }

    @Test
    void getTrilhas_ordenaAreaPreferidaPrimeiro() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(
            com.platform.modules.profile.UserPreferences.builder()
                .userId(userId).preferredArea("HUMANAS").build()));
        // Ordem natural: Matemática (EXATAS) antes de Ciências Humanas (HUMANAS).
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Matemática", "Ciências Humanas"));
        when(questionRepository.countBySubject("Matemática")).thenReturn(10L);
        when(questionRepository.countBySubject("Ciências Humanas")).thenReturn(8L);
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(eq(userId), any())).thenReturn(0L);
        when(questionRepository.findDistinctExamTypesBySubject(any())).thenReturn(List.of("ENEM"));
        when(questionRepository.countDifficultiesBySubject(any()))
            .thenReturn(List.<Object[]>of(new Object[]{"MEDIUM", 5L}));
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(eq(userId), any(), eq("IN_PROGRESS")))
            .thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        assertThat(trilhas).hasSize(2);
        // A área preferida (HUMANAS) vem primeiro, mesmo tendo aparecido depois na ordem natural.
        assertThat(trilhas.get(0).id()).isEqualTo("Ciências Humanas");
        assertThat(trilhas.get(0).area()).isEqualTo("HUMANAS");
        assertThat(trilhas.get(1).id()).isEqualTo("Matemática");
        assertThat(trilhas.get(1).area()).isEqualTo("EXATAS");
    }

    @Test
    void getQuestionsForTrilha_skipsInvalidQuestions_andNeverExposesAnswerKey() {
        UUID qId = UUID.randomUUID();
        Question valid = questionWithOptions(qId, UUID.randomUUID(), UUID.randomUUID(), "MEDIUM");
        Question noStatement = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY");
        noStatement.setStatement(null);
        Question noOptions = new Question();
        noOptions.setQuestionId(UUID.randomUUID());
        noOptions.setStatement("Sem alternativas");
        when(questionRepository.findBySubjectWithOptions(trilha))
            .thenReturn(List.of(valid, noStatement, noOptions));

        var response = roletaService.getQuestionsForTrilha(trilha);

        assertThat(response.trilhaId()).isEqualTo(trilha);
        assertThat(response.questions()).hasSize(1);
        assertThat(response.questions().get(0).id()).isEqualTo(qId.toString());
        assertThat(response.questions().get(0).options()).hasSize(2);
        // DTO de alternativa não tem campo de gabarito — verificação estrutural
        assertThat(com.platform.modules.roleta.dto.TrilhaQuestionsResponse.OptionItem.class.getRecordComponents())
            .extracting(java.lang.reflect.RecordComponent::getName)
            .doesNotContain("correct", "isCorrect");
    }

    // ---------- getActiveSession ----------

    @Test
    void getActiveSession_returnsMappedSessionWhenPresent_andEmptyOtherwise() {
        RoletaSession session = session(userId, "IN_PROGRESS", 0, 1);
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.of(session));
        when(answerRepository.findUsedQuestionIds(sessionId)).thenReturn(List.of());

        Optional<StartSessionResponse> active = roletaService.getActiveSession(trilha, "ana@x.com");
        assertThat(active).isPresent();
        assertThat(active.get().sessionId()).isEqualTo(sessionId.toString());

        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, "Outra", "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        assertThat(roletaService.getActiveSession("Outra", "ana@x.com")).isEmpty();
    }

    // ---------- roletas gerenciadas (coexistindo) ----------

    @Test
    void getTrilhas_appendsManagedRoleta_unlockedWithPlanGate() {
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of());
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        // heartsService.status (lenient) => premium=false

        UUID rid = UUID.randomUUID();
        RoletaTrilha managed = RoletaTrilha.builder().id(rid).name("Premium R").emoji("💎")
            .planGate("PREMIUM").selectionMode("TAGS").tags(java.util.Set.of("bio")).active(true).build();
        when(roletaTrilhaRepository.findByActiveTrueOrderByPositionAsc()).thenReturn(List.of(managed));
        Question q = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY");
        when(questionRepository.findByTagsWithOptions(any())).thenReturn(List.of(q));
        when(answerRepository.countDistinctQuestionsForUserAndTrilha(userId, rid.toString())).thenReturn(0L);
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, rid.toString(), "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        var trilhas = roletaService.getTrilhas("ana@x.com");

        assertThat(trilhas).hasSize(1);
        var item = trilhas.get(0);
        assertThat(item.id()).isEqualTo(rid.toString());
        assertThat(item.requiredLevel()).isZero();      // fora do trail-unlock
        assertThat(item.locked()).isFalse();
        assertThat(item.planGate()).isEqualTo("PREMIUM");
        assertThat(item.premiumLocked()).isTrue();       // usuário free
        assertThat(item.questionCount()).isEqualTo(1);
    }

    @Test
    void getQuestionsForTrilha_managedUuid_resolvesManagedAndSkipsSubjectFallback() {
        UUID rid = UUID.randomUUID();
        RoletaTrilha managed = RoletaTrilha.builder().id(rid).selectionMode("QUESTIONS")
            .questionIds(java.util.Set.of(UUID.randomUUID())).build();
        when(roletaTrilhaRepository.findById(rid)).thenReturn(Optional.of(managed));
        Question q = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY");
        when(questionRepository.findWithOptionsByIds(any())).thenReturn(List.of(q));

        var resp = roletaService.getQuestionsForTrilha(rid.toString());

        assertThat(resp.trilhaId()).isEqualTo(rid.toString());
        assertThat(resp.questions()).hasSize(1);
        verify(questionRepository, never()).findBySubjectWithOptions(any());
    }

    @Test
    void getQuestionsForTrilha_subjectString_fallsBackToSubject() {
        Question q = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY");
        when(questionRepository.findBySubjectWithOptions("Matemática")).thenReturn(List.of(q));

        var resp = roletaService.getQuestionsForTrilha("Matemática");

        assertThat(resp.questions()).hasSize(1);
        verify(roletaTrilhaRepository, never()).findById(any());
    }

    @Test
    void getQuestionsForTrilha_neverDevolveOBancoInteiroDeUmaVez() {
        // Regressão: antes o endpoint devolvia TODA a disciplina numa resposta só (bastava abrir o
        // painel de rede para extrair o banco inteiro). Agora corta em QUESTIONS_BATCH_SIZE (40).
        List<Question> bigPool = new java.util.ArrayList<>();
        for (int i = 0; i < 120; i++) {
            bigPool.add(questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY"));
        }
        when(questionRepository.findBySubjectWithOptions("Matemática")).thenReturn(bigPool);

        var resp = roletaService.getQuestionsForTrilha("Matemática");

        assertThat(resp.questions()).hasSizeLessThanOrEqualTo(40);
    }

    @Test
    void getQuestionsForTrilha_excludeIds_naoRepeteQuestoesJaObtidas() {
        UUID keepId = UUID.randomUUID();
        UUID excludedId = UUID.randomUUID();
        Question keep = questionWithOptions(keepId, UUID.randomUUID(), UUID.randomUUID(), "EASY");
        Question excluded = questionWithOptions(excludedId, UUID.randomUUID(), UUID.randomUUID(), "EASY");
        when(questionRepository.findBySubjectWithOptions("Matemática")).thenReturn(List.of(keep, excluded));

        var resp = roletaService.getQuestionsForTrilha("Matemática", java.util.Set.of(excludedId.toString()));

        assertThat(resp.questions()).hasSize(1);
        assertThat(resp.questions().get(0).id()).isEqualTo(keepId.toString());
    }

    // ---------- A1: acesso à trilha e pertença da questão (antifarm) ----------

    private static org.springframework.http.HttpStatus statusOf(Throwable e) {
        return ((BusinessException) e).getStatus();
    }

    @Test
    void startSession_unknownTrilha_isNotFound_andCreatesNothing() {
        assertThatThrownBy(() -> roletaService.startSession(new StartSessionRequest("farm-1"), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void startSession_xpLockedTrilha_isForbidden() {
        // "Matemática" é a 2ª trilha: libera com 100 XP; o aluno tem 0.
        when(questionRepository.findDistinctSubjects()).thenReturn(List.of("Biologia", trilha));
        when(questionRepository.countBySubject("Biologia")).thenReturn(5L);
        when(questionRepository.findDistinctExamTypesBySubject("Biologia")).thenReturn(List.of("ENEM"));

        assertThatThrownBy(() -> roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN);
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void startSession_premiumTrilhaForFreeUser_isPaymentRequired() {
        when(subjectOverrideRepository.findAll()).thenReturn(List.of(
            com.platform.modules.roleta.entity.RoletaSubjectOverride.builder()
                .subject(trilha).planGate(com.platform.modules.roleta.entity.RoletaTrilha.GATE_PREMIUM).build()));

        assertThatThrownBy(() -> roletaService.startSession(new StartSessionRequest(trilha), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.PAYMENT_REQUIRED);
    }

    @Test
    void getQuestionsForTrilha_forStudent_checksAccess() {
        assertThatThrownBy(() -> roletaService.getQuestionsForTrilha("infinita:NAO_EXISTE", java.util.Set.of(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(questionRepository, never()).findByExamTypeWithOptions(anyString());
    }

    @Test
    void startSession_restartLimitPerDay_isEnforced() {
        when(sessionRepository.findByUserIdAndTrilhaIdAndStatus(userId, trilha, "IN_PROGRESS"))
            .thenReturn(Optional.empty());
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of(UUID.randomUUID()));
        when(sessionRepository.countByUserIdAndTrilhaIdAndCycleStartTrueAndStartedAtAfter(eq(userId), eq(trilha), any()))
            .thenReturn((long) RoletaService.DEFAULT_MAX_RESTARTS_PER_DAY);

        assertThatThrownBy(() -> roletaService.startSession(new StartSessionRequest(trilha, true), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.BAD_REQUEST);
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void submitAnswer_questionFromAnotherSubject_isNotFound_andNothingIsCredited() {
        UUID questionId = UUID.randomUUID();
        UUID correctId = UUID.randomUUID();
        Question q = questionWithOptions(questionId, correctId, UUID.randomUUID(), "EASY");
        q.setSubject("Física"); // não é a trilha da sessão
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session(userId, "IN_PROGRESS", 0, 0)));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(questionId.toString(), correctId.toString()), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(answerRepository, never()).save(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void submitAnswer_questionFromDraftExam_isNotFound() {
        UUID questionId = UUID.randomUUID();
        UUID correctId = UUID.randomUUID();
        Question q = questionWithOptions(questionId, correctId, UUID.randomUUID(), "EASY");
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session(userId, "IN_PROGRESS", 0, 0)));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));
        when(questionRepository.findExamStatusAndTypeByQuestionId(questionId))
            .thenReturn(java.util.Collections.singletonList(new Object[]{"DRAFT", "ENEM"}));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(questionId.toString(), correctId.toString()), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
    }

    @Test
    void submitAnswer_questionAlreadyAnsweredInThisCycle_isRejected() {
        // Abrir uma sessão nova não pode liberar de novo o par (questão, correta) já respondido.
        UUID questionId = UUID.randomUUID();
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session(userId, "IN_PROGRESS", 0, 0)));
        when(answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(userId, trilha))
            .thenReturn(List.of(questionId));

        assertThatThrownBy(() -> roletaService.submitAnswer(sessionId.toString(),
                new SubmitRoletaAnswerRequest(questionId.toString(), UUID.randomUUID().toString()), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.BAD_REQUEST);
        verify(questionRepository, never()).findWithOptionsById(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void activatePowerUp_revealOnQuestionOutsideTrilha_isNotFound_andPowerUpIsNotConsumed() {
        UUID questionId = UUID.randomUUID();
        Question q = questionWithOptions(questionId, UUID.randomUUID(), UUID.randomUUID(), "EASY");
        q.setSubject("Física");
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session(userId, "IN_PROGRESS", 0, 0)));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));

        assertThatThrownBy(() -> roletaService.activatePowerUp(sessionId.toString(), "reveal_answer",
                questionId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(RoletaServiceTest::statusOf)
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(powerUpService, never()).consume(any(), anyString());
    }

    @Test
    void questionBelongsToTrilha_infinitaChecksExamFamily() {
        Question q = questionWithOptions(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "EASY");
        assertThat(roletaService.questionBelongsToTrilha("infinita:ENEM", q)).isTrue();
        assertThat(roletaService.questionBelongsToTrilha("infinita:FUVEST", q)).isFalse();
        q.setQuestionType("multiple");
        assertThat(roletaService.questionBelongsToTrilha("infinita:ENEM", q)).isFalse();
    }
}
