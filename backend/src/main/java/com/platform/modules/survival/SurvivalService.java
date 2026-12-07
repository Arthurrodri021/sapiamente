package com.platform.modules.survival;

import com.platform.shared.service.StudyStreakService;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.exams.ExamOriginUtil;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.modules.review.ReviewService;
import com.platform.modules.survival.dto.SubmitSurvivalAnswerRequest;
import com.platform.modules.survival.dto.SurvivalAnswerResponse;
import com.platform.modules.survival.dto.SurvivalQuestion;
import com.platform.modules.survival.dto.SurvivalStateResponse;
import com.platform.modules.survival.entity.SurvivalRun;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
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
 * Dinâmica 3 — Modo Sobrevivência (Morte Súbita). O aluno responde uma questão por vez, com
 * dificuldade progressiva; 1 vida — o primeiro erro encerra a rodada. O objetivo é a maior
 * sequência de acertos, cujo recorde no ciclo alimenta o ranking SURVIVAL (semanal, modo MAX).
 * A questão é servida sem gabarito e a correção é sempre no servidor (anti-fraude).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SurvivalService {

    // Progressão de dificuldade por ofensiva: 0–2 fácil, 3–5 média, 6+ difícil.
    private static final int MEDIUM_AT_STREAK = 3;
    private static final int HARD_AT_STREAK = 6;

    private final UserRepository userRepository;
    private final QuestionRepository questionRepository;
    private final SurvivalRunRepository runRepository;
    private final RankingService rankingService;
    private final HeartsService heartsService;
    private final UserProgressRepository userProgressRepository;
    private final ExamRepository examRepository;
    private final ChallengeProgressService challengeProgressService;
    private final ReviewService reviewService;
    private final StudyStreakService studyStreakService;

    /** Inicia uma rodada (ou retoma a que estiver em andamento) e devolve a questão pendente. */
    @Transactional
    public SurvivalStateResponse start(String email) {
        User user = findUser(email);
        SurvivalRun run = runRepository
            .findFirstByUserIdAndStatusOrderByStartedAtDesc(user.getId(), "IN_PROGRESS")
            .orElse(null);

        if (run != null && run.getCurrentQuestionId() != null) {
            Question q = loadQuestion(run.getCurrentQuestionId());
            if (q != null) {
                return new SurvivalStateResponse(run.getId().toString(), run.getStreak(), toQuestion(q));
            }
            // Questão pendente sumiu (prova editada/removida): serve outra sem perder a ofensiva.
        }

        if (run == null) {
            // Morte Súbita custa corações: precisa de ao menos 1 para iniciar (debitado ao perder).
            UserProgress progress = loadProgress(user);
            if (heartsService.status(user.getId(), progress).blocked()) {
                throw BusinessException.paymentRequired(
                    "Sem corações para a Morte Súbita. Aguarde a recarga ou assine o Premium.");
            }
            run = SurvivalRun.builder().userId(user.getId()).streak(0)
                .startedAt(Instant.now()).seenQuestionIds("").build();
        }
        Question first = pickNext(run);
        if (first == null) {
            throw BusinessException.badRequest("Ainda não há questões disponíveis para a Morte Súbita.");
        }
        assignQuestion(run, first);
        runRepository.save(run);
        return new SurvivalStateResponse(run.getId().toString(), run.getStreak(), toQuestion(first));
    }

    /** Responde a questão pendente. Acerto → próxima; erro → morte súbita (encerra e ranqueia). */
    @Transactional
    public SurvivalAnswerResponse answer(String email, SubmitSurvivalAnswerRequest request) {
        User user = findUser(email);
        SurvivalRun run = runRepository.findById(UUID.fromString(request.runId()))
            .orElseThrow(() -> BusinessException.notFound("Rodada não encontrada."));
        if (!run.getUserId().equals(user.getId())) {
            throw BusinessException.forbidden("Esta rodada não é sua.");
        }
        if (!"IN_PROGRESS".equals(run.getStatus()) || run.getCurrentQuestionId() == null) {
            throw BusinessException.badRequest("Esta rodada já foi encerrada.");
        }

        Question q = loadQuestion(run.getCurrentQuestionId());
        if (q == null) {
            throw BusinessException.badRequest("A questão desta rodada não está mais disponível.");
        }
        String correctOptionId = q.getOptions().stream()
            .filter(QuestionOption::isCorrect).findFirst()
            .map(o -> o.getAnswerId().toString()).orElse(null);
        boolean correct = correctOptionId != null && correctOptionId.equals(request.selectedOptionId());

        // Meta ANSWER_QUESTIONS (conta toda questão respondida na dinâmica). Passa o subject
        // para os desafios que filtram por conteúdo (disciplina).
        challengeProgressService.answeredQuestion(user.getId(), q.getSubject());
        // Ofensiva: responder já conta o dia de estudo (não só ao finalizar a sessão).
        studyStreakService.recordStudy(user);

        if (!correct) {
            // Morte súbita: debita 1 coração REAL (Free; Premium no-op) e encerra a rodada.
            UserProgress progress = loadProgress(user);
            heartsService.consumeOnWrong(user.getId(), progress);
            // Revisar meus erros: a questão errada entra/reseta na fila de revisão.
            reviewService.recordWrong(user.getId(), q.getQuestionId(), ReviewService.SRC_SURVIVAL);

            int finalStreak = run.getStreak();
            run.setStatus("FINISHED");
            run.setFinishedAt(Instant.now());
            run.setCurrentQuestionId(null);
            run.setCurrentDifficulty(null);
            runRepository.save(run);

            Integer rank = recordAndRank(user.getId(), finalStreak);
            log.info("event=survival_over user_id={} streak={}", user.getId(), finalStreak);
            return new SurvivalAnswerResponse(false, finalStreak, true, false, correctOptionId, null, rank);
        }

        // Acerto: sobe a ofensiva e serve a próxima (mais difícil conforme progride).
        run.setStreak(run.getStreak() + 1);
        challengeProgressService.reachedCorrectStreak(user.getId(), run.getStreak(), q.getSubject()); // meta CORRECT_STREAK
        Question next = pickNext(run);
        if (next == null) {
            // Sobreviveu a todas as questões disponíveis — vitória.
            int finalStreak = run.getStreak();
            run.setStatus("FINISHED");
            run.setFinishedAt(Instant.now());
            run.setCurrentQuestionId(null);
            run.setCurrentDifficulty(null);
            runRepository.save(run);

            Integer rank = recordAndRank(user.getId(), finalStreak);
            log.info("event=survival_victory user_id={} streak={}", user.getId(), finalStreak);
            return new SurvivalAnswerResponse(true, finalStreak, true, true, correctOptionId, null, rank);
        }

        assignQuestion(run, next);
        runRepository.save(run);
        return new SurvivalAnswerResponse(true, run.getStreak(), false, false,
            correctOptionId, toQuestion(next), null);
    }

    /** Registra a ofensiva final no ranking (MAX) e devolve a posição do usuário no ciclo. */
    private Integer recordAndRank(UUID userId, int streak) {
        if (streak <= 0) return null; // ofensiva zero não entra no ranking
        rankingService.record(RankingBoards.SURVIVAL, RankingPeriod.WEEKLY, userId, streak, 0, RankingService.Mode.MAX);
        int rank = rankingService.rankOf(RankingBoards.SURVIVAL, RankingPeriod.WEEKLY, userId);
        return rank > 0 ? rank : null;
    }

    /** Sorteia a próxima questão na dificuldade-alvo (fallback: qualquer dificuldade), sem repetir. */
    private Question pickNext(SurvivalRun run) {
        Set<UUID> seen = parseSeen(run.getSeenQuestionIds());
        String targetDifficulty = difficultyForStreak(run.getStreak());

        List<UUID> pool = new ArrayList<>(
            questionRepository.findPublishedSingleChoiceIdsByDifficulty(targetDifficulty));
        pool.removeAll(seen);
        if (pool.isEmpty()) {
            // Sem questões novas na dificuldade-alvo → amplia para todas as dificuldades.
            pool = new ArrayList<>(questionRepository.findPublishedSingleChoiceIds());
            pool.removeAll(seen);
        }
        if (pool.isEmpty()) return null;

        UUID chosen = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        return loadQuestion(chosen);
    }

    private void assignQuestion(SurvivalRun run, Question q) {
        run.setCurrentQuestionId(q.getQuestionId());
        run.setCurrentDifficulty(q.getDifficulty());
        Set<UUID> seen = parseSeen(run.getSeenQuestionIds());
        seen.add(q.getQuestionId());
        run.setSeenQuestionIds(seen.stream().map(UUID::toString).collect(Collectors.joining(",")));
    }

    /** 0–2 acertos → fácil; 3–5 → média; 6+ → difícil (dificuldade progressiva do PDF). */
    private String difficultyForStreak(int streak) {
        if (streak >= HARD_AT_STREAK) return "HARD";
        if (streak >= MEDIUM_AT_STREAK) return "MEDIUM";
        return "EASY";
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

    private SurvivalQuestion toQuestion(Question q) {
        List<SurvivalQuestion.Option> options = q.getOptions().stream()
            .sorted(Comparator.comparingInt(QuestionOption::getPosition))
            .map(o -> new SurvivalQuestion.Option(
                o.getAnswerId().toString(),
                o.getLabel() != null ? o.getLabel() : String.valueOf((char) ('A' + o.getPosition())),
                o.getStatement()))
            .toList();
        return new SurvivalQuestion(q.getQuestionId().toString(), q.getStatement(),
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
