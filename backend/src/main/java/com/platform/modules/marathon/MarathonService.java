package com.platform.modules.marathon;

import com.platform.shared.service.StudyStreakService;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.exams.ExamOriginUtil;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.marathon.dto.MarathonAnswerResponse;
import com.platform.modules.marathon.dto.MarathonQuestion;
import com.platform.modules.marathon.dto.MarathonStateResponse;
import com.platform.modules.marathon.dto.MarathonSummaryResponse;
import com.platform.modules.marathon.dto.SubmitMarathonAnswerRequest;
import com.platform.modules.marathon.entity.MarathonSession;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.modules.review.ReviewService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Dinâmica 2 — Maratona de Pontos Ilimitada (Grinding de Volume). Sessão endless: cada acerto pontua
 * {@value #BASE_POINTS} × multiplicador de combo (consistência), somando de forma CUMULATIVA no board
 * MARATHON (semanal, modo ADD). Errar zera o combo mas não encerra a sessão. Questão servida uma por
 * vez, sem gabarito; correção sempre no servidor. Anti-repetição por sessão (reinicia ao esgotar o
 * acervo, mantendo o endless).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarathonService {

    static final int BASE_POINTS = 10;
    private static final int COMBO_STEP = 5;      // a cada 5 acertos seguidos o multiplicador sobe
    private static final double MULT_STEP = 0.5;  // +0,5×
    private static final double MAX_MULT = 3.0;   // teto do multiplicador

    private final UserRepository userRepository;
    private final QuestionRepository questionRepository;
    private final MarathonSessionRepository sessionRepository;
    private final RankingService rankingService;
    private final HeartsService heartsService;
    private final UserProgressRepository userProgressRepository;
    private final ExamRepository examRepository;
    private final ChallengeProgressService challengeProgressService;
    private final SettingsService settingsService;
    private final ReviewService reviewService;
    private final StudyStreakService studyStreakService;

    /** Inicia uma sessão (ou retoma a em andamento) e devolve a questão pendente. */
    @Transactional
    public MarathonStateResponse start(String email) {
        User user = findUser(email);
        MarathonSession session = sessionRepository
            .findFirstByUserIdAndStatusOrderByStartedAtDesc(user.getId(), "IN_PROGRESS")
            .orElse(null);

        if (session != null && session.getCurrentQuestionId() != null) {
            Question q = loadQuestion(session.getCurrentQuestionId());
            if (q != null) {
                return new MarathonStateResponse(session.getId().toString(), session.getSessionPoints(),
                    session.getCombo(), multiplier(session.getCombo()), toQuestion(q));
            }
            // Questão pendente sumiu (prova editada/removida): serve outra sem perder o combo.
        }

        if (session == null) {
            // Cada entrada na Maratona custa corações (Free; Premium não paga). 402 se sem corações.
            UserProgress progress = loadProgress(user);
            int cost = settingsService.getInt(SettingKeys.MARATHON_START_HEARTS_COST, 1);
            heartsService.spend(user.getId(), progress, cost);
            session = MarathonSession.builder().userId(user.getId())
                .startedAt(Instant.now()).seenQuestionIds("").build();
        }
        Question first = pickNext(session);
        if (first == null) {
            throw BusinessException.badRequest("Ainda não há questões disponíveis para a Maratona.");
        }
        assignQuestion(session, first);
        sessionRepository.save(session);
        return new MarathonStateResponse(session.getId().toString(), session.getSessionPoints(),
            session.getCombo(), multiplier(session.getCombo()), toQuestion(first));
    }

    /** Responde a questão pendente. Acerto → pontua (combo↑) e soma ao ranking; erro → zera o combo. */
    @Transactional
    public MarathonAnswerResponse answer(String email, SubmitMarathonAnswerRequest request) {
        User user = findUser(email);
        MarathonSession session = sessionRepository.findById(UUID.fromString(request.sessionId()))
            .orElseThrow(() -> BusinessException.notFound("Sessão não encontrada."));
        if (!session.getUserId().equals(user.getId())) {
            throw BusinessException.forbidden("Esta sessão não é sua.");
        }
        if (!"IN_PROGRESS".equals(session.getStatus()) || session.getCurrentQuestionId() == null) {
            throw BusinessException.badRequest("Esta sessão já foi encerrada.");
        }

        Question q = loadQuestion(session.getCurrentQuestionId());
        if (q == null) {
            throw BusinessException.badRequest("A questão desta sessão não está mais disponível.");
        }
        String correctOptionId = q.getOptions().stream()
            .filter(QuestionOption::isCorrect).findFirst()
            .map(o -> o.getAnswerId().toString()).orElse(null);
        boolean correct = correctOptionId != null && correctOptionId.equals(request.selectedOptionId());

        challengeProgressService.answeredQuestion(user.getId(), q.getSubject()); // meta ANSWER_QUESTIONS (com filtro de conteúdo)
        // Ofensiva: responder já conta o dia de estudo (não só ao finalizar a sessão).
        studyStreakService.recordStudy(user);

        session.setTotalAnswered(session.getTotalAnswered() + 1);
        long pointsGained = 0;
        if (correct) {
            session.setCombo(session.getCombo() + 1);
            challengeProgressService.reachedCorrectStreak(user.getId(), session.getCombo(), q.getSubject()); // meta CORRECT_STREAK
            session.setTotalCorrect(session.getTotalCorrect() + 1);
            pointsGained = pointsFor(session.getCombo());
            session.setSessionPoints(session.getSessionPoints() + pointsGained);
            // Ranking cumulativo (ADD): soma os pontos deste acerto à janela semanal.
            rankingService.record(RankingBoards.MARATHON, RankingPeriod.WEEKLY,
                user.getId(), pointsGained, 0, RankingService.Mode.ADD);
        } else {
            session.setCombo(0); // perde o combo, mas segue jogando (endless)
            // Revisar meus erros: a questão errada entra/reseta na fila de revisão.
            reviewService.recordWrong(user.getId(), q.getQuestionId(), ReviewService.SRC_MARATHON);
        }

        Question next = pickNext(session);
        if (next != null) {
            assignQuestion(session, next);
        } else {
            session.setCurrentQuestionId(null); // acervo vazio (não deve ocorrer com banco populado)
        }
        sessionRepository.save(session);

        return new MarathonAnswerResponse(correct, correctOptionId, session.getCombo(),
            multiplier(session.getCombo()), pointsGained, session.getSessionPoints(),
            next != null ? toQuestion(next) : null);
    }

    /** Encerra a sessão em andamento do usuário e devolve o resumo + posição no ranking do ciclo. */
    @Transactional
    public MarathonSummaryResponse end(String email) {
        User user = findUser(email);
        MarathonSession session = sessionRepository
            .findFirstByUserIdAndStatusOrderByStartedAtDesc(user.getId(), "IN_PROGRESS")
            .orElseThrow(() -> BusinessException.badRequest("Nenhuma sessão de Maratona em andamento."));
        session.setStatus("ENDED");
        session.setEndedAt(Instant.now());
        session.setCurrentQuestionId(null);
        sessionRepository.save(session);

        int rank = rankingService.rankOf(RankingBoards.MARATHON, RankingPeriod.WEEKLY, user.getId());
        log.info("event=marathon_ended user_id={} points={} correct={}/{}",
            user.getId(), session.getSessionPoints(), session.getTotalCorrect(), session.getTotalAnswered());
        return new MarathonSummaryResponse(session.getSessionPoints(), session.getTotalCorrect(),
            session.getTotalAnswered(), rank > 0 ? rank : null);
    }

    /** Multiplicador do combo: 1× base, +0,5× a cada 5 acertos seguidos, teto de 3×. */
    private double multiplier(int combo) {
        return Math.min(1.0 + (combo / COMBO_STEP) * MULT_STEP, MAX_MULT);
    }

    private long pointsFor(int combo) {
        return Math.round(BASE_POINTS * multiplier(combo));
    }

    /** Sorteia a próxima questão (qualquer dificuldade), sem repetir; ao esgotar, reinicia (endless). */
    private Question pickNext(MarathonSession session) {
        Set<UUID> seen = parseSeen(session.getSeenQuestionIds());
        List<UUID> all = questionRepository.findPublishedSingleChoiceIds();

        List<UUID> pool = new ArrayList<>(all);
        pool.removeAll(seen);
        if (pool.isEmpty()) {
            // Esgotou o acervo → recomeça o ciclo (mantém o modo endless), evitando repetir a atual.
            session.setSeenQuestionIds("");
            pool = new ArrayList<>(all);
            if (session.getCurrentQuestionId() != null) pool.remove(session.getCurrentQuestionId());
        }
        if (pool.isEmpty()) return null;

        UUID chosen = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        return loadQuestion(chosen);
    }

    private void assignQuestion(MarathonSession session, Question q) {
        session.setCurrentQuestionId(q.getQuestionId());
        Set<UUID> seen = parseSeen(session.getSeenQuestionIds());
        seen.add(q.getQuestionId());
        session.setSeenQuestionIds(seen.stream().map(UUID::toString).collect(Collectors.joining(",")));
    }

    private Set<UUID> parseSeen(String csv) {
        if (csv == null || csv.isBlank()) return new LinkedHashSet<>();
        return Arrays.stream(csv.split(","))
            .map(String::trim).filter(s -> !s.isEmpty())
            .map(UUID::fromString)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Question loadQuestion(UUID id) {
        return questionRepository.findWithOptionsById(id).orElse(null);
    }

    private MarathonQuestion toQuestion(Question q) {
        List<MarathonQuestion.Option> options = q.getOptions().stream()
            .sorted(Comparator.comparingInt(QuestionOption::getPosition))
            .map(o -> new MarathonQuestion.Option(
                o.getAnswerId().toString(),
                o.getLabel() != null ? o.getLabel() : String.valueOf((char) ('A' + o.getPosition())),
                o.getStatement()))
            .toList();
        return new MarathonQuestion(q.getQuestionId().toString(), q.getStatement(),
            q.getSubject(), q.getDifficulty(), originOf(q), options);
    }

    /** Rótulo de origem ("ENEM 2023") da prova da questão, ou "" quando não há prova associada. */
    private String originOf(Question q) {
        if (q.getExamId() == null) return "";
        return examRepository.findById(q.getExamId()).map(ExamOriginUtil::originLabel).orElse("");
    }

    private UserProgress loadProgress(User user) {
        return userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }
}
