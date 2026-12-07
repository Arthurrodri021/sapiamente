package com.platform.modules.exams;

import com.platform.modules.exams.dto.AttemptResumeResponse;
import com.platform.modules.exams.dto.AttemptStartResponse;
import com.platform.modules.exams.dto.FinishAttemptResponse;
import com.platform.modules.exams.dto.QuestionResponse;
import com.platform.modules.exams.dto.SubmitAnswerRequest;
import com.platform.modules.exams.entity.*;
import com.platform.modules.exams.repository.*;
import com.platform.modules.exams.scoring.EnemApproximationStrategy;
import com.platform.modules.exams.scoring.ScoreStrategyFactory;
import com.platform.modules.exams.scoring.SimpleScoreStrategy;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.AchievementEngine;
import com.platform.shared.service.TrailService;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock ExamRepository examRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock ExamAttemptRepository examAttemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock ScoreStrategyFactory scoreStrategyFactory;
    @Mock XpService xpService;
    @Mock TrailService trailService;
    @Mock PlanResolverService planResolver;
    @Mock CoinService coinService;
    @Mock SettingsService settingsService;
    @Mock AchievementEngine achievementEngine;
    @Mock com.platform.modules.exams.scoring.tri.TriEnemScoringService triScoringService;
    @Mock com.platform.modules.challenges.ChallengeProgressService challengeProgressService;
    @Mock com.platform.modules.review.ReviewService reviewService;
    @Mock com.platform.modules.ads.AdsService adsService;
    @Mock com.platform.shared.service.StudyStreakService studyStreakService;
    @InjectMocks AttemptService attemptService;

    private final UUID userId = UUID.randomUUID();
    private final UUID examId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
    }

    private Exam exam(String name, Integer year, String type, Integer duration) {
        Exam e = new Exam();
        e.setExamId(examId);
        e.setExamCode("CODE");
        e.setName(name);
        e.setYear(year);
        e.setExamType(type);
        e.setDuration(duration);
        return e;
    }

    private ExamAttempt attempt(UUID ownerId, String status) {
        return ExamAttempt.builder()
            .id(attemptId)
            .userId(ownerId)
            .examId(examId)
            .examTitle("ENEM 2025")
            .status(status)
            .totalQuestions(4)
            .build();
    }

    private Question question(UUID id, String difficulty, String subject) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setExamId(examId);
        q.setQuestionCode("Q-" + id);
        q.setDifficulty(difficulty);
        q.setSubject(subject);
        return q;
    }

    /** Questão de prova com seleção de língua: optionText "ingles"/"espanhol" ou null (neutra). */
    private Question langQuestion(UUID id, String optionText) {
        Question q = question(id, "MEDIUM", "Linguagens");
        q.setLanguage("pt_br");
        q.setOptionText(optionText);
        return q;
    }

    private QuestionOption option(UUID id, boolean correct, int position) {
        QuestionOption o = new QuestionOption();
        o.setAnswerId(id);
        o.setStatement("Alternativa " + position);
        o.setCorrect(correct);
        o.setPosition(position);
        return o;
    }

    // ---------- startAttempt ----------

    @Test
    void startAttempt_createsInProgressAttemptWithTitleIncludingYear() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0);
            a.setId(attemptId);
            return a;
        });

        AttemptStartResponse response = attemptService.startAttempt(examId.toString(), null, "ana@x.com");

        assertThat(response.status()).isEqualTo("IN_PROGRESS");
        assertThat(response.examTitle()).isEqualTo("ENEM 2025");
        assertThat(response.totalQuestions()).isEqualTo(45);
        assertThat(response.durationMinutes()).isEqualTo(120);
        assertThat(response.startedAt()).isNotNull();

        ArgumentCaptor<ExamAttempt> captor = ArgumentCaptor.forClass(ExamAttempt.class);
        verify(examAttemptRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
    }

    @Test
    void startAttempt_unknownExam_isNotFound() {
        when(examRepository.findById(examId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptService.startAttempt(examId.toString(), null, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void startAttempt_draftExam_isNotFound_andNothingIsCreatedOrCharged() {
        Exam draft = exam("ENEM", 2025, "ENEM", 120);
        draft.setStatus("DRAFT");
        when(examRepository.findById(examId)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> attemptService.startAttempt(examId.toString(), null, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);

        verify(examAttemptRepository, never()).save(any());
        verifyNoInteractions(coinService);
    }

    @Test
    void startAttempt_draftExam_adminCanTestBeforePublishing() {
        user.getRoles().add(new com.platform.shared.entity.Role(1, "ADMIN"));
        Exam draft = exam("ENEM", 2025, "ENEM", 120);
        draft.setStatus("DRAFT");
        when(examRepository.findById(examId)).thenReturn(Optional.of(draft));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0);
            a.setId(attemptId);
            return a;
        });

        AttemptStartResponse response = attemptService.startAttempt(examId.toString(), null, "ana@x.com");

        assertThat(response.status()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void startAttempt_invalidExamId_isNotFound() {
        assertThatThrownBy(() -> attemptService.startAttempt("nao-e-uuid", null, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void startAttempt_freePlan_debitsCoins() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(planResolver.isPremium(userId)).thenReturn(false);
        when(settingsService.getInt(eq(SettingKeys.SIMULADO_FREE_COST_COINS), anyInt())).thenReturn(150);
        UserProgress progress = UserProgress.builder().user(user).coins(300).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0); a.setId(attemptId); return a;
        });

        attemptService.startAttempt(examId.toString(), null, "ana@x.com");

        verify(coinService).debit(progress, 150, CoinService.TYPE_SIMULADO_SPEND, examId.toString());
    }

    @Test
    void startAttempt_freePlanWithAdReward_consumesRewardInsteadOfCoinsOrVoucher() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(planResolver.isPremium(userId)).thenReturn(false);
        UserProgress progress = UserProgress.builder().user(user).coins(300).freeSimuladoVouchers(1).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0); a.setId(attemptId); return a;
        });

        attemptService.startAttempt(examId.toString(), null, true, "ana@x.com");

        verify(adsService).consumeSimuladoStartReward(userId, examId.toString());
        verify(coinService, never()).debit(any(), anyInt(), any(), any());
        assertThat(progress.getFreeSimuladoVouchers()).isEqualTo(1); // voucher preservado
    }

    @Test
    void startAttempt_adRewardUnavailable_doesNotCreateAttempt() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(planResolver.isPremium(userId)).thenReturn(false);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).coins(300).build()));
        doThrow(BusinessException.badRequest("indisponível"))
            .when(adsService).consumeSimuladoStartReward(any(), any());

        assertThatThrownBy(() -> attemptService.startAttempt(examId.toString(), null, true, "ana@x.com"))
            .isInstanceOf(BusinessException.class);

        verify(examAttemptRepository, never()).save(any());
        verify(coinService, never()).debit(any(), anyInt(), any(), any());
    }

    @Test
    void startAttempt_freePlanWithoutCoins_isPaymentRequired() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(planResolver.isPremium(userId)).thenReturn(false);
        when(settingsService.getInt(eq(SettingKeys.SIMULADO_FREE_COST_COINS), anyInt())).thenReturn(150);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).coins(10).build()));
        doThrow(BusinessException.paymentRequired("Moedas insuficientes"))
            .when(coinService).debit(any(), eq(150), any(), any());

        assertThatThrownBy(() -> attemptService.startAttempt(examId.toString(), null, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.PAYMENT_REQUIRED);

        verify(examAttemptRepository, never()).save(any());
    }

    @Test
    void startAttempt_premium_doesNotCharge() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);
        when(planResolver.isPremium(userId)).thenReturn(true);
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0); a.setId(attemptId); return a;
        });

        attemptService.startAttempt(examId.toString(), null, "ana@x.com");

        verify(coinService, never()).debit(any(), anyInt(), any(), any());
    }

    @Test
    void startAttempt_reusesOngoingAttempt_withoutCharging() {
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        // Caminho de reuso não reconta as questões (usa o total já gravado na tentativa).
        when(examAttemptRepository.findFirstByUserIdAndExamIdAndStatus(userId, examId, "IN_PROGRESS"))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));

        AttemptStartResponse response = attemptService.startAttempt(examId.toString(), null, "ana@x.com");

        assertThat(response.attemptId()).isEqualTo(attemptId.toString());
        verify(examAttemptRepository, never()).save(any());
        verify(coinService, never()).debit(any(), anyInt(), any(), any());
    }

    // ---------- seleção de língua estrangeira ----------

    @Test
    void startAttempt_languageSelection_filtersCountByChosenLanguage() {
        Exam e = exam("ENEM", 2025, "ENEM", 330);
        e.setHasLanguageSelection(true);
        when(examRepository.findById(examId)).thenReturn(Optional.of(e));
        when(planResolver.isPremium(userId)).thenReturn(true);
        when(questionRepository.findByExamIdOrdered(examId)).thenReturn(List.of(
            langQuestion(UUID.randomUUID(), null),        // neutra
            langQuestion(UUID.randomUUID(), null),        // neutra
            langQuestion(UUID.randomUUID(), "ingles"),    // inglês
            langQuestion(UUID.randomUUID(), "espanhol")   // espanhol
        ));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0); a.setId(attemptId); return a;
        });

        AttemptStartResponse response = attemptService.startAttempt(examId.toString(), "en", "ana@x.com");

        // 2 neutras + 1 inglês; o espanhol fica de fora.
        assertThat(response.totalQuestions()).isEqualTo(3);

        ArgumentCaptor<ExamAttempt> captor = ArgumentCaptor.forClass(ExamAttempt.class);
        verify(examAttemptRepository).save(captor.capture());
        assertThat(captor.getValue().getSelectedLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getTotalQuestions()).isEqualTo(3);
    }

    @Test
    void startAttempt_languageSelection_withoutLanguage_isBadRequest() {
        Exam e = exam("ENEM", 2025, "ENEM", 330);
        e.setHasLanguageSelection(true);
        when(examRepository.findById(examId)).thenReturn(Optional.of(e));

        assertThatThrownBy(() -> attemptService.startAttempt(examId.toString(), null, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(examAttemptRepository, never()).save(any());
        verify(coinService, never()).debit(any(), anyInt(), any(), any());
    }

    @Test
    void getQuestion_languageSelection_hidesOtherLanguage() {
        UUID espId = UUID.randomUUID();
        Question neutral = langQuestion(UUID.randomUUID(), null);
        neutral.setStatement("Comum");
        Question ing = langQuestion(UUID.randomUUID(), "ingles");
        Question esp = langQuestion(espId, "espanhol");
        esp.setStatement("¿Pregunta?");
        esp.getOptions().add(option(UUID.randomUUID(), true, 0));

        ExamAttempt att = attempt(userId, "IN_PROGRESS");
        att.setSelectedLanguage("es");
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(att));
        when(questionRepository.findByExamIdOrdered(examId)).thenReturn(List.of(neutral, ing, esp));
        when(questionRepository.findWithOptionsById(espId)).thenReturn(Optional.of(esp));

        // Lista filtrada = [neutra, espanhol]; a questão nº 2 deve ser a de espanhol (inglês some).
        QuestionResponse response = attemptService.getQuestion(attemptId.toString(), 2, "ana@x.com");
        assertThat(response.statement()).isEqualTo("¿Pregunta?");
    }

    // ---------- ownership ----------

    @Test
    void submitAnswer_onAnotherUsersAttempt_isForbidden() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(UUID.randomUUID(), "IN_PROGRESS")));

        assertThatThrownBy(() -> attemptService.submitAnswer(attemptId.toString(),
                new SubmitAnswerRequest(UUID.randomUUID().toString(), UUID.randomUUID().toString(), null, 10),
                "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        verify(attemptAnswerRepository, never()).save(any());
    }

    @Test
    void finishAttempt_onAnotherUsersAttempt_isForbidden() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(UUID.randomUUID(), "IN_PROGRESS")));

        assertThatThrownBy(() -> attemptService.finishAttempt(attemptId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void getQuestion_onAnotherUsersAttempt_isForbidden() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(UUID.randomUUID(), "IN_PROGRESS")));

        assertThatThrownBy(() -> attemptService.getQuestion(attemptId.toString(), 1, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ---------- getQuestion ----------

    @Test
    void getQuestion_outOfRange_isNotFound() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findByExamIdOrdered(examId))
            .thenReturn(List.of(question(UUID.randomUUID(), "EASY", "Matemática")));

        assertThatThrownBy(() -> attemptService.getQuestion(attemptId.toString(), 2, "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void getQuestion_inProgressAttempt_neverExposesCorrectOption() {
        UUID qId = UUID.randomUUID();
        Question q = question(qId, "EASY", "Matemática");
        q.setStatement("2 + 2 = ?");
        q.getOptions().add(option(UUID.randomUUID(), true, 0));
        q.getOptions().add(option(UUID.randomUUID(), false, 1));

        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findByExamIdOrdered(examId)).thenReturn(List.of(q));
        when(questionRepository.findWithOptionsById(qId)).thenReturn(Optional.of(q));

        QuestionResponse response = attemptService.getQuestion(attemptId.toString(), 1, "ana@x.com");

        assertThat(response.number()).isEqualTo(1);
        assertThat(response.statement()).isEqualTo("2 + 2 = ?");
        assertThat(response.options()).hasSize(2);
        assertThat(response.options()).allMatch(o -> !o.isCorrect()); // gabarito escondido
    }

    @Test
    void getQuestion_finishedAttempt_revealsCorrectOption() {
        UUID qId = UUID.randomUUID();
        UUID correctId = UUID.randomUUID();
        Question q = question(qId, "EASY", "Matemática");
        q.setStatement("2 + 2 = ?");
        q.getOptions().add(option(correctId, true, 0));
        q.getOptions().add(option(UUID.randomUUID(), false, 1));

        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "FINISHED")));
        when(questionRepository.findByExamIdOrdered(examId)).thenReturn(List.of(q));
        when(questionRepository.findWithOptionsById(qId)).thenReturn(Optional.of(q));

        QuestionResponse response = attemptService.getQuestion(attemptId.toString(), 1, "ana@x.com");

        assertThat(response.options())
            .filteredOn(QuestionResponse.OptionResponse::isCorrect)
            .extracting(QuestionResponse.OptionResponse::id)
            .containsExactly(correctId.toString());
    }

    // ---------- submitAnswer ----------

    @Test
    void submitAnswer_newAnswer_persistsCorrectnessFromOption() {
        UUID questionId = UUID.randomUUID();
        UUID optionId = UUID.randomUUID();
        Question q = question(questionId, "EASY", "Matemática");
        q.getOptions().add(option(optionId, true, 0));
        q.getOptions().add(option(UUID.randomUUID(), false, 1));
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));
        when(attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId))
            .thenReturn(Optional.empty());

        boolean saved = attemptService.submitAnswer(attemptId.toString(),
            new SubmitAnswerRequest(questionId.toString(), optionId.toString(), null, 94), "ana@x.com");

        assertThat(saved).isTrue();
        ArgumentCaptor<AttemptAnswer> captor = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(captor.capture());
        assertThat(captor.getValue().isCorrect()).isTrue();
        assertThat(captor.getValue().getTimeSpentSeconds()).isEqualTo(94);
        assertThat(captor.getValue().getQuestionId()).isEqualTo(questionId);
        assertThat(captor.getValue().getSelectedOptionIds()).isEqualTo(optionId.toString());
    }

    @Test
    void submitAnswer_existingAnswer_isUpdatedInsteadOfDuplicated() {
        UUID questionId = UUID.randomUUID();
        UUID newOptionId = UUID.randomUUID();
        Question q = question(questionId, "EASY", "Matemática");
        q.getOptions().add(option(UUID.randomUUID(), true, 0)); // a correta é outra
        q.getOptions().add(option(newOptionId, false, 1));
        AttemptAnswer existing = AttemptAnswer.builder()
            .attemptId(attemptId).questionId(questionId)
            .selectedOptionId(UUID.randomUUID()).correct(true).timeSpentSeconds(10)
            .build();

        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));
        when(attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId))
            .thenReturn(Optional.of(existing));

        attemptService.submitAnswer(attemptId.toString(),
            new SubmitAnswerRequest(questionId.toString(), newOptionId.toString(), null, 30), "ana@x.com");

        assertThat(existing.getSelectedOptionId()).isEqualTo(newOptionId);
        assertThat(existing.isCorrect()).isFalse();
        assertThat(existing.getTimeSpentSeconds()).isEqualTo(30);
        verify(attemptAnswerRepository).save(existing);
    }

    @Test
    void submitAnswer_multipleChoice_correctOnlyWhenExactSetMatches() {
        UUID questionId = UUID.randomUUID();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        Question q = question(questionId, "MEDIUM", "Física");
        q.setQuestionType("multiple");
        q.getOptions().add(option(a, true, 0));
        q.getOptions().add(option(b, true, 1));
        q.getOptions().add(option(c, false, 2));
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));
        when(attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId))
            .thenReturn(Optional.empty());

        attemptService.submitAnswer(attemptId.toString(),
            new SubmitAnswerRequest(questionId.toString(), null, List.of(a.toString(), b.toString()), 12), "ana@x.com");

        ArgumentCaptor<AttemptAnswer> captor = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(captor.capture());
        assertThat(captor.getValue().isCorrect()).isTrue();
        assertThat(captor.getValue().getSelectedOptionIds()).contains(a.toString(), b.toString());
    }

    @Test
    void submitAnswer_multipleChoice_partialSelectionIsWrong() {
        UUID questionId = UUID.randomUUID();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        Question q = question(questionId, "MEDIUM", "Física");
        q.setQuestionType("multiple");
        q.getOptions().add(option(a, true, 0));
        q.getOptions().add(option(b, true, 1));
        q.getOptions().add(option(c, false, 2));
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));
        when(attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId))
            .thenReturn(Optional.empty());

        attemptService.submitAnswer(attemptId.toString(),
            new SubmitAnswerRequest(questionId.toString(), null, List.of(a.toString()), 12), "ana@x.com");

        ArgumentCaptor<AttemptAnswer> captor = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(captor.capture());
        assertThat(captor.getValue().isCorrect()).isFalse();
    }

    @Test
    void submitAnswer_rejectsOptionFromAnotherQuestion() {
        UUID questionId = UUID.randomUUID();
        Question q = question(questionId, "EASY", "Mat");
        q.getOptions().add(option(UUID.randomUUID(), true, 0));
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));
        when(questionRepository.findWithOptionsById(questionId)).thenReturn(Optional.of(q));

        assertThatThrownBy(() -> attemptService.submitAnswer(attemptId.toString(),
                new SubmitAnswerRequest(questionId.toString(), UUID.randomUUID().toString(), null, 5), "ana@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(attemptAnswerRepository, never()).save(any());
    }

    @Test
    void submitAnswer_afterAttemptFinished_isRejected() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "FINISHED")));

        assertThatThrownBy(() -> attemptService.submitAnswer(attemptId.toString(),
                new SubmitAnswerRequest(UUID.randomUUID().toString(), UUID.randomUUID().toString(), null, 5),
                "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(attemptAnswerRepository, never()).save(any());
    }

    // ---------- finishAttempt ----------

    @Test
    void finishAttempt_calculatesPercentageXpStreakAndSubjectPerformance() {
        ExamAttempt attempt = attempt(userId, "IN_PROGRESS");
        UUID q1 = UUID.randomUUID(); // EASY correta
        UUID q2 = UUID.randomUUID(); // MEDIUM correta
        UUID q3 = UUID.randomUUID(); // HARD correta
        UUID q4 = UUID.randomUUID(); // errada

        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(attemptAnswerRepository.countByAttemptIdAndCorrect(attemptId, true)).thenReturn(3);
        UserProgress progress = UserProgress.builder().user(user).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(attemptAnswerRepository.findByAttemptId(attemptId)).thenReturn(List.of(
            AttemptAnswer.builder().attemptId(attemptId).questionId(q1).selectedOptionId(UUID.randomUUID()).correct(true).build(),
            AttemptAnswer.builder().attemptId(attemptId).questionId(q2).selectedOptionId(UUID.randomUUID()).correct(true).build(),
            AttemptAnswer.builder().attemptId(attemptId).questionId(q3).selectedOptionId(UUID.randomUUID()).correct(true).build(),
            AttemptAnswer.builder().attemptId(attemptId).questionId(q4).selectedOptionId(UUID.randomUUID()).correct(false).build()
        ));
        when(questionRepository.findById(q1)).thenReturn(Optional.of(question(q1, "EASY", "Matemática")));
        when(questionRepository.findById(q2)).thenReturn(Optional.of(question(q2, "MEDIUM", "Matemática")));
        when(questionRepository.findById(q3)).thenReturn(Optional.of(question(q3, "HARD", "Física")));
        when(attemptAnswerRepository.findSubjectStatsByAttemptId(attemptId)).thenReturn(List.of(
            new Object[]{"Física", 2L, 1L},
            new Object[]{"Matemática", 2L, 2L}
        ));
        when(attemptAnswerRepository.sumTimeSpentByAttemptId(attemptId)).thenReturn(200L);
        when(attemptAnswerRepository.countByAttemptId(attemptId)).thenReturn(4); // 4 respondidas
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(attemptAnswerRepository.findDifficultyStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(scoreStrategyFactory.select(eq("CUSTOM"), any())).thenReturn(new SimpleScoreStrategy());

        FinishAttemptResponse response = attemptService.finishAttempt(attemptId.toString(), "ana@x.com");

        assertThat(response.status()).isEqualTo("FINISHED");
        assertThat(attempt.getStatus()).isEqualTo("FINISHED");
        assertThat(attempt.getFinishedAt()).isNotNull();
        assertThat(attempt.getPercentage()).isEqualTo(75.0);
        assertThat(response.score().percentage()).isEqualTo(75.0);
        assertThat(response.score().strategy()).isEqualTo("SIMPLE");
        assertThat(response.xpEarned()).isEqualTo(20 + 2 + 3 + 5); // bônus + E/M/D corretas
        assertThat(response.avgTimePerQuestionSeconds()).isEqualTo(50); // 200s / 4 respondidas
        assertThat(response.subjectPerformance())
            .extracting(FinishAttemptResponse.SubjectPerformance::subject,
                        FinishAttemptResponse.SubjectPerformance::percentage)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("Matemática", 100.0),
                org.assertj.core.groups.Tuple.tuple("Física", 50.0));

        verify(xpService).credit(progress, 30, "exam_finish");
        verify(xpService).updateStreak(user, progress);
        verify(trailService).advance(user);
    }

    @Test
    void finishAttempt_enemExamWithDifficultyData_returnsEnemApproximation() {
        ExamAttempt attempt = attempt(userId, "IN_PROGRESS");
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(attemptAnswerRepository.countByAttemptIdAndCorrect(attemptId, true)).thenReturn(3);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(attemptAnswerRepository.findByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.findSubjectStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.sumTimeSpentByAttemptId(attemptId)).thenReturn(0L);
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("ENEM", 2025, "ENEM", 120)));
        when(attemptAnswerRepository.findDifficultyStatsByAttemptId(attemptId)).thenReturn(List.of(
            new Object[]{"EASY", 2, 2},
            new Object[]{"MEDIUM", 1, 1},
            new Object[]{"HARD", 1, 0}
        ));
        when(scoreStrategyFactory.select(eq("ENEM"), any())).thenReturn(new EnemApproximationStrategy());

        FinishAttemptResponse response = attemptService.finishAttempt(attemptId.toString(), "ana@x.com");

        assertThat(response.score().strategy()).isEqualTo("ENEM_APPROXIMATION");
        assertThat(response.score().officialScore()).isFalse();
        assertThat(response.score().estimatedScoreMin()).isNotNull();
        assertThat(response.score().estimatedScoreMax()).isNotNull();
        assertThat(response.score().coherence()).isEqualTo("HIGH");
        assertThat(response.score().difficultyBreakdown().easyCorrect()).isEqualTo(2);
        assertThat(response.score().difficultyBreakdown().hardTotal()).isEqualTo(1);
    }

    @Test
    void finishAttempt_alreadyFinished_isRejected() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "FINISHED")));

        assertThatThrownBy(() -> attemptService.finishAttempt(attemptId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(xpService, never()).credit(any(), anyInt(), any());
    }

    // ---------- getResult (revisão: nota read-only, sem efeitos colaterais) ----------

    @Test
    void getResult_finishedAttempt_premiumUser_returnsScoreWithoutSideEffects() {
        ExamAttempt att = attempt(userId, "FINISHED");
        att.setCorrectAnswers(3); // 3/4 = 75%
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(att));
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(scoreStrategyFactory.select(eq("CUSTOM"), any())).thenReturn(new SimpleScoreStrategy());
        when(triScoringService.score(any(), any(), any()))
            .thenReturn(new FinishAttemptResponse.TriResult(false, List.of()));
        when(planResolver.isPremium(userId)).thenReturn(true);

        FinishAttemptResponse response = attemptService.getResult(attemptId.toString(), "ana@x.com");

        assertThat(response.status()).isEqualTo("FINISHED");
        assertThat(response.score().percentage()).isEqualTo(75.0);
        assertThat(response.score().strategy()).isEqualTo("SIMPLE");
        assertThat(response.xpEarned()).isZero();
        assertThat(response.unlockedAchievements()).isEmpty();
        assertThat(response.triResult()).isNotNull();
        assertThat(response.locked()).isFalse();

        // Nenhum efeito colateral: não credita XP/streak/trilha/conquistas nem regrava a tentativa.
        verify(xpService, never()).credit(any(), anyInt(), any());
        verify(xpService, never()).updateStreak(any(), any());
        verify(trailService, never()).advance(any());
        verify(achievementEngine, never()).onSimuladoFinished(any(), any(), any(), anyDouble());
        verify(examAttemptRepository, never()).save(any());
    }

    @Test
    void getResult_finishedAttempt_freeUser_redactsScoreAndMarksLocked() {
        ExamAttempt att = attempt(userId, "FINISHED");
        att.setCorrectAnswers(3); // 3/4 = 75%, mas o Free não pode ver
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(att));
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(scoreStrategyFactory.select(eq("CUSTOM"), any())).thenReturn(new SimpleScoreStrategy());
        when(triScoringService.score(any(), any(), any()))
            .thenReturn(new FinishAttemptResponse.TriResult(true,
                List.of(new FinishAttemptResponse.TriAreaScore("Matemática", 650.0, 1.5, 0.3, 20, 20, false, "CALIBRATED", true))));
        when(planResolver.isPremium(userId)).thenReturn(false);

        FinishAttemptResponse response = attemptService.getResult(attemptId.toString(), "ana@x.com");

        assertThat(response.locked()).isTrue();
        assertThat(response.score().percentage()).isZero();
        assertThat(response.score().correctAnswers()).isZero();
        assertThat(response.score().totalQuestions()).isEqualTo(4); // não é sensível, mantido
        assertThat(response.score().estimatedScoreMin()).isNull();
        assertThat(response.score().estimatedScoreMax()).isNull();
        assertThat(response.subjectPerformance()).isEmpty();
        assertThat(response.triResult().applied()).isFalse();
        assertThat(response.triResult().areas()).isEmpty();
        // Tempo e XP não são sensíveis — seguem visíveis mesmo ofuscado.
        assertThat(response.xpEarned()).isZero();
    }

    @Test
    void unlockScoreWithAd_freeUser_unlocksAndLaterResultIsNotRedacted() {
        ExamAttempt att = attempt(userId, "FINISHED");
        att.setCorrectAnswers(3);
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(att));
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(scoreStrategyFactory.select(eq("CUSTOM"), any())).thenReturn(new SimpleScoreStrategy());
        when(triScoringService.score(any(), any(), any()))
            .thenReturn(new FinishAttemptResponse.TriResult(false, List.of()));
        when(planResolver.isPremium(userId)).thenReturn(false);

        FinishAttemptResponse unlocked = attemptService.unlockScoreWithAd(attemptId.toString(), "ana@x.com");

        verify(adsService).consumeScoreUnlockReward(userId, attemptId.toString());
        assertThat(att.getScoreUnlockedAt()).isNotNull();
        assertThat(unlocked.locked()).isFalse();
        assertThat(unlocked.score().correctAnswers()).isEqualTo(3);

        // Reconsulta: não ofusca mais e não cobra outro anúncio.
        FinishAttemptResponse again = attemptService.getResult(attemptId.toString(), "ana@x.com");
        assertThat(again.locked()).isFalse();
        attemptService.unlockScoreWithAd(attemptId.toString(), "ana@x.com");
        verify(adsService, times(1)).consumeScoreUnlockReward(any(), any());
    }

    @Test
    void getResult_attemptNotFinished_isRejected() {
        when(examAttemptRepository.findById(attemptId))
            .thenReturn(Optional.of(attempt(userId, "IN_PROGRESS")));

        assertThatThrownBy(() -> attemptService.getResult(attemptId.toString(), "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---------- listAttempts (paywall: Concluídos não vaza nota pro Free) ----------

    @Test
    void listAttempts_freeUser_finishedAttempt_redactsScoreAndMarksLocked() {
        ExamAttempt att = attempt(userId, "FINISHED");
        att.setCorrectAnswers(3);
        att.setPercentage(75.0);
        att.setStartedAt(java.time.Instant.now());
        when(examAttemptRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(att));
        when(attemptAnswerRepository.countByAttemptId(attemptId)).thenReturn(4);
        when(planResolver.isPremium(userId)).thenReturn(false);

        List<com.platform.modules.exams.dto.AttemptSummaryResponse> result =
            attemptService.listAttempts("ana@x.com", null);

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.locked()).isTrue();
            assertThat(r.correctAnswers()).isZero();
            assertThat(r.percentage()).isZero();
            assertThat(r.totalQuestions()).isEqualTo(4); // não sensível, mantido
        });
    }

    @Test
    void listAttempts_premiumUser_finishedAttempt_keepsRealScore() {
        ExamAttempt att = attempt(userId, "FINISHED");
        att.setCorrectAnswers(3);
        att.setPercentage(75.0);
        att.setStartedAt(java.time.Instant.now());
        when(examAttemptRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(att));
        when(attemptAnswerRepository.countByAttemptId(attemptId)).thenReturn(4);
        when(planResolver.isPremium(userId)).thenReturn(true);

        List<com.platform.modules.exams.dto.AttemptSummaryResponse> result =
            attemptService.listAttempts("ana@x.com", null);

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.locked()).isFalse();
            assertThat(r.correctAnswers()).isEqualTo(3);
            assertThat(r.percentage()).isEqualTo(75.0);
        });
    }

    @Test
    void listAttempts_freeUser_inProgressAttempt_isNeverRedacted() {
        ExamAttempt att = attempt(userId, "IN_PROGRESS");
        att.setStartedAt(java.time.Instant.now());
        when(examAttemptRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(att));
        when(attemptAnswerRepository.countByAttemptId(attemptId)).thenReturn(2);
        when(planResolver.isPremium(userId)).thenReturn(false);

        List<com.platform.modules.exams.dto.AttemptSummaryResponse> result =
            attemptService.listAttempts("ana@x.com", null);

        assertThat(result).singleElement().satisfies(r -> assertThat(r.locked()).isFalse());
    }

    // ---------- tempo esgotado (encerramento por prazo) ----------

    /** Cria uma tentativa IN_PROGRESS cujo prazo já venceu (relógio rodando, âncora no passado). */
    private ExamAttempt expiredAttempt() {
        ExamAttempt att = attempt(userId, "IN_PROGRESS");
        att.setTimeRemainingSeconds(3600);
        att.setTimerRunning(true);
        att.setTimerUpdatedAt(java.time.Instant.now().minusSeconds(7200)); // 2h atrás → expirado
        return att;
    }

    @Test
    void submitAnswer_afterTimeExpired_isRejected() {
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(expiredAttempt()));
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));

        assertThatThrownBy(() -> attemptService.submitAnswer(attemptId.toString(),
                new SubmitAnswerRequest(UUID.randomUUID().toString(), UUID.randomUUID().toString(), null, 5),
                "ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(attemptAnswerRepository, never()).save(any());
    }

    @Test
    void resumeAttempt_afterTimeExpired_autoFinishes() {
        ExamAttempt att = expiredAttempt();
        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(att));
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(attemptAnswerRepository.countByAttemptIdAndCorrect(attemptId, true)).thenReturn(0);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(attemptAnswerRepository.findByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.findSubjectStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.sumTimeSpentByAttemptId(attemptId)).thenReturn(0L);
        when(attemptAnswerRepository.findDifficultyStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(scoreStrategyFactory.select(any(), any())).thenReturn(new SimpleScoreStrategy());

        AttemptResumeResponse res = attemptService.resumeAttempt(attemptId.toString(), "ana@x.com");

        assertThat(res.status()).isEqualTo("FINISHED");
        assertThat(res.timeRemainingSeconds()).isEqualTo(0);
        assertThat(att.getStatus()).isEqualTo("FINISHED");
        assertThat(att.getFinishedAt()).isNotNull();
        verify(trailService).advance(user);
    }

    @Test
    void finishAttempt_delegatesTrailAdvanceToTrailService() {
        ExamAttempt attempt = attempt(userId, "IN_PROGRESS");

        when(examAttemptRepository.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(attemptAnswerRepository.countByAttemptIdAndCorrect(attemptId, true)).thenReturn(0);
        when(userProgressRepository.findByUserId(userId))
            .thenReturn(Optional.of(UserProgress.builder().user(user).build()));
        when(attemptAnswerRepository.findByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.findSubjectStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(attemptAnswerRepository.sumTimeSpentByAttemptId(attemptId)).thenReturn(0L);
        when(examRepository.findById(examId)).thenReturn(Optional.of(exam("Simulado", null, "CUSTOM", 60)));
        when(attemptAnswerRepository.findDifficultyStatsByAttemptId(attemptId)).thenReturn(List.of());
        when(scoreStrategyFactory.select(any(), any())).thenReturn(new SimpleScoreStrategy());

        attemptService.finishAttempt(attemptId.toString(), "ana@x.com");

        verify(trailService).advance(user);
    }
}
