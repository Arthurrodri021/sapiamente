package com.platform.modules.dailychallenge;

import com.platform.modules.dailychallenge.dto.DailyChallengeResponse;
import com.platform.modules.dailychallenge.dto.DailyChallengeResponse.Option;
import com.platform.modules.dailychallenge.dto.DailyChallengeReviewResponse;
import com.platform.modules.dailychallenge.dto.DailyChallengeResponse.QuestionItem;
import com.platform.modules.dailychallenge.dto.DailyChallengeResponse.Result;
import com.platform.modules.dailychallenge.dto.SubmitDailyChallengeRequest;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.dailychallenge.entity.DailyChallenge;
import com.platform.modules.dailychallenge.entity.DailyChallengeAttempt;
import com.platform.modules.exams.ExamOriginUtil;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.RankingService;
import com.platform.modules.review.ReviewService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Dinâmica 1 — Desafios Diários Limitados. Um bloco fixo de {@value #BLOCK_SIZE} questões por dia
 * (o mesmo para todos, sorteado deterministicamente pela data), 1 tentativa por usuário/dia. O
 * bloco é composto por {@value #HARD_COUNT} questões difíceis + {@value #MEDIUM_COUNT} médias e
 * evita repetir questões que já saíram em desafios anteriores (sem repetição enquanto houver acervo
 * inédito). O relógio começa ao jogar (created attempt — {@link #start}, ou ao abrir para clientes
 * antigos) e o tempo é medido no servidor no envio. A
 * pontuação pondera precisão (peso alto) e velocidade (desempate), alimenta o ranking
 * DAILY_CHALLENGE e a conclusão mantém a ofensiva.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DailyChallengeService {

    static final int HARD_COUNT = 3;   // composição do bloco: 3 difíceis...
    static final int MEDIUM_COUNT = 2; // ...+ 2 médias
    static final int BLOCK_SIZE = HARD_COUNT + MEDIUM_COUNT; // 5 questões por dia
    static final int POINTS_PER_CORRECT = 10; // pontuação amigável: 5 questões → 0..50
    private static final int COMPLETE_XP = 20;

    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final QuestionRepository questionRepository;
    private final ReviewService reviewService;
    private final DailyChallengeRepository challengeRepository;
    private final DailyChallengeAttemptRepository attemptRepository;
    private final RankingService rankingService;
    private final XpService xpService;
    private final SettingsService settingsService;
    private final ExamRepository examRepository;
    private final ChallengeProgressService challengeProgressService;

    @Transactional
    public DailyChallengeResponse getToday(String email) {
        return getToday(email, false);
    }

    /**
     * @param deferStart {@code true} (web/app atuais): só consulta — sem tentativa ainda, responde
     *                   {@code AVAILABLE} sem as questões e NÃO liga o relógio; quem joga chama
     *                   {@link #start}. {@code false} (apps antigos): abrir já inicia o relógio.
     */
    @Transactional
    public DailyChallengeResponse getToday(String email, boolean deferStart) {
        User user = findUser(email);
        LocalDate date = today();
        DailyChallenge challenge = getOrCreate(date);
        if (challenge.getQuestionIds().isEmpty()) {
            return new DailyChallengeResponse(date, "NO_QUESTIONS", List.of(), null);
        }
        DailyChallengeAttempt attempt = attemptRepository
            .findByUserIdAndChallengeDate(user.getId(), date).orElse(null);
        if (attempt != null && attempt.getFinishedAt() != null) {
            return new DailyChallengeResponse(date, "FINISHED", List.of(), resultOf(attempt));
        }
        if (attempt == null && deferStart) {
            // Ainda não jogou: não mostra as questões nem liga o relógio (o anúncio/escolha do
            // aluno antes de jogar não entra no tempo, que é o desempate do ranking).
            return new DailyChallengeResponse(date, "AVAILABLE", List.of(), null);
        }
        if (attempt == null) {
            // Jogar inicia o relógio (medição de tempo é server-side no envio).
            attemptRepository.save(DailyChallengeAttempt.builder()
                .userId(user.getId()).challengeDate(date).startedAt(Instant.now())
                .total(challenge.getQuestionIds().size()).build());
        }
        return new DailyChallengeResponse(date, "IN_PROGRESS", loadQuestions(challenge.getQuestionIds()), null);
    }

    /** "Jogar": inicia o relógio (se ainda não começou) e devolve as questões. Idempotente. */
    @Transactional
    public DailyChallengeResponse start(String email) {
        return getToday(email, false);
    }

    @Transactional
    public DailyChallengeResponse submit(String email, SubmitDailyChallengeRequest request) {
        User user = findUser(email);
        LocalDate date = today();
        DailyChallengeAttempt attempt = attemptRepository
            .findByUserIdAndChallengeDate(user.getId(), date)
            .orElseThrow(() -> BusinessException.badRequest("Abra o desafio de hoje antes de enviar."));
        if (attempt.getFinishedAt() != null) {
            throw BusinessException.badRequest("Você já concluiu o desafio de hoje. Volte amanhã!");
        }
        DailyChallenge challenge = getOrCreate(date);

        Map<UUID, Question> byId = questionRepository.findWithOptionsByIds(challenge.getQuestionIds())
            .stream().collect(Collectors.toMap(Question::getQuestionId, q -> q, (a, b) -> a));
        Map<String, String> selected = new HashMap<>();
        if (request != null && request.answers() != null) {
            for (SubmitDailyChallengeRequest.Answer a : request.answers()) {
                if (a.questionId() != null && a.selectedOptionId() != null) {
                    selected.put(a.questionId(), a.selectedOptionId());
                }
            }
        }

        int correct = 0;
        for (UUID qid : challenge.getQuestionIds()) {
            Question q = byId.get(qid);
            String sel = selected.get(qid.toString());
            if (q == null || sel == null) continue;
            challengeProgressService.answeredQuestion(user.getId(), q.getSubject()); // meta ANSWER_QUESTIONS (com filtro de conteúdo)
            boolean ok = q.getOptions().stream()
                .filter(o -> o.getAnswerId().toString().equals(sel))
                .findFirst().map(QuestionOption::isCorrect).orElse(false);
            if (ok) correct++;
            else reviewService.recordWrong(user.getId(), qid, ReviewService.SRC_DAILY);
        }
        int total = challenge.getQuestionIds().size();
        long timeMs = Math.max(0, Duration.between(attempt.getStartedAt(), Instant.now()).toMillis());
        // Pontuação amigável: POINTS_PER_CORRECT por acerto (0..50). A VELOCIDADE não entra no número —
        // vira desempate no ranking (tiebreak = tempo; menos tempo fica na frente em caso de empate).
        long points = (long) correct * POINTS_PER_CORRECT;

        attempt.setFinishedAt(Instant.now());
        attempt.setCorrectCount(correct);
        attempt.setTotal(total);
        attempt.setTimeMs(timeMs);
        attempt.setScore(points);
        attempt.setSelectedAnswers(serializeSelected(selected)); // guarda p/ a revisão pós-conclusão
        attemptRepository.save(attempt);

        rankingService.record(RankingBoards.DAILY_CHALLENGE, RankingPeriod.DAILY,
            user.getId(), points, timeMs, RankingService.Mode.MAX);

        // Recompensa + ofensiva (conecta a conclusão à manutenção do streak — Oportunidade do PDF).
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        xpService.credit(progress, COMPLETE_XP, "daily_challenge");
        xpService.updateStreak(user, progress);
        userProgressRepository.save(progress);

        log.info("event=daily_challenge_done user_id={} correct={}/{} time_ms={} points={}",
            user.getId(), correct, total, timeMs, points);
        return new DailyChallengeResponse(date, "FINISHED", List.of(), resultOf(attempt));
    }

    /** Revisão do desafio de hoje: gabarito + alternativa marcada + explicação de cada alternativa. */
    @Transactional(readOnly = true)
    public DailyChallengeReviewResponse review(String email) {
        User user = findUser(email);
        LocalDate date = today();
        DailyChallengeAttempt attempt = attemptRepository.findByUserIdAndChallengeDate(user.getId(), date)
            .filter(a -> a.getFinishedAt() != null)
            .orElseThrow(() -> BusinessException.badRequest("Conclua o desafio de hoje para revisar."));

        DailyChallenge challenge = getOrCreate(date);
        Map<UUID, Question> byId = questionRepository.findWithOptionsByIds(challenge.getQuestionIds()).stream()
            .collect(Collectors.toMap(Question::getQuestionId, q -> q, (a, b) -> a));
        Map<UUID, String> originByExam = originMap(byId.values());
        Map<String, String> selected = parseSelected(attempt.getSelectedAnswers());

        List<DailyChallengeReviewResponse.Item> items = new ArrayList<>();
        for (UUID qid : challenge.getQuestionIds()) {
            Question q = byId.get(qid);
            if (q == null) continue;
            String selOpt = selected.get(qid.toString());
            String origin = q.getExamId() != null ? originByExam.getOrDefault(q.getExamId(), "") : "";
            boolean correctQ = false;
            List<DailyChallengeReviewResponse.Option> opts = new ArrayList<>();
            for (QuestionOption o : q.getOptions().stream()
                    .sorted(Comparator.comparingInt(QuestionOption::getPosition)).toList()) {
                String oid = o.getAnswerId().toString();
                boolean sel = oid.equals(selOpt);
                if (sel && o.isCorrect()) correctQ = true;
                opts.add(new DailyChallengeReviewResponse.Option(
                    oid,
                    o.getLabel() != null ? o.getLabel() : String.valueOf((char) ('A' + o.getPosition())),
                    o.getStatement(), o.isCorrect(), sel, o.getComment()));
            }
            items.add(new DailyChallengeReviewResponse.Item(
                q.getQuestionId().toString(), q.getStatement(), q.getSubject(), q.getDifficulty(),
                origin, selOpt, correctQ, opts));
        }
        return new DailyChallengeReviewResponse(items);
    }

    private String serializeSelected(Map<String, String> selected) {
        return selected.entrySet().stream()
            .map(e -> e.getKey() + ":" + e.getValue())
            .collect(Collectors.joining(","));
    }

    private Map<String, String> parseSelected(String csv) {
        Map<String, String> map = new HashMap<>();
        if (csv == null || csv.isBlank()) return map;
        for (String pair : csv.split(",")) {
            String[] kv = pair.split(":", 2);
            if (kv.length == 2) map.put(kv[0], kv[1]);
        }
        return map;
    }

    /**
     * Bloco do dia: gera (uma vez) de forma determinística pela data — {@value #HARD_COUNT} questões
     * difíceis + {@value #MEDIUM_COUNT} médias, priorizando questões que nunca saíram em desafios
     * anteriores (sem repetição). Se o acervo de uma dificuldade se esgotar, completa com repetidas
     * dessa dificuldade e, em último caso, com qualquer questão single-choice — para nunca entregar
     * um bloco incompleto.
     */
    private DailyChallenge getOrCreate(LocalDate date) {
        return challengeRepository.findById(date).orElseGet(() -> {
            Set<UUID> used = new HashSet<>(challengeRepository.findAllUsedQuestionIds());
            Random rng = new Random(date.toEpochDay());
            LinkedHashSet<UUID> block = new LinkedHashSet<>();
            block.addAll(pickByDifficulty("HARD", HARD_COUNT, used, block, rng));
            block.addAll(pickByDifficulty("MEDIUM", MEDIUM_COUNT, used, block, rng));
            if (block.size() < BLOCK_SIZE) topUpAny(block, used, rng);
            return challengeRepository.save(DailyChallenge.builder()
                .challengeDate(date).questionIds(new ArrayList<>(block)).build());
        });
    }

    /**
     * Sorteia até {@code count} questões single-choice publicadas de uma dificuldade, deterministicamente
     * (pelo {@code rng} semeado pela data). Prioriza as inéditas (fora de {@code used}); só recorre a
     * repetidas se o acervo inédito daquela dificuldade acabar. Exclui o que já está em {@code already}.
     */
    private List<UUID> pickByDifficulty(String difficulty, int count, Set<UUID> used,
                                        Collection<UUID> already, Random rng) {
        List<UUID> pool = new ArrayList<>(
            questionRepository.findPublishedSingleChoiceIdsByDifficulty(difficulty));
        pool.removeAll(already);
        Collections.shuffle(pool, rng);
        List<UUID> chosen = new ArrayList<>(count);
        for (UUID id : pool) { if (chosen.size() >= count) break; if (!used.contains(id)) chosen.add(id); }
        for (UUID id : pool) { if (chosen.size() >= count) break; if (!chosen.contains(id)) chosen.add(id); }
        return chosen;
    }

    /** Preenche o que faltar do bloco com qualquer questão single-choice (inéditas primeiro). */
    private void topUpAny(Set<UUID> block, Set<UUID> used, Random rng) {
        List<UUID> pool = new ArrayList<>(questionRepository.findPublishedSingleChoiceIds());
        pool.removeAll(block);
        Collections.shuffle(pool, rng);
        for (UUID id : pool) { if (block.size() >= BLOCK_SIZE) return; if (!used.contains(id)) block.add(id); }
        for (UUID id : pool) { if (block.size() >= BLOCK_SIZE) return; block.add(id); }
    }

    private List<QuestionItem> loadQuestions(List<UUID> ids) {
        Map<UUID, Question> byId = questionRepository.findWithOptionsByIds(ids).stream()
            .collect(Collectors.toMap(Question::getQuestionId, q -> q, (a, b) -> a));
        Map<UUID, String> originByExam = originMap(byId.values());
        List<QuestionItem> items = new ArrayList<>();
        for (UUID id : ids) {
            Question q = byId.get(id);
            if (q != null) items.add(toItem(q, originByExam));
        }
        return items;
    }

    /** Mapa examId → rótulo de origem ("ENEM 2023") das questões dadas (mesmo padrão da Roleta). */
    private Map<UUID, String> originMap(Collection<Question> questions) {
        Set<UUID> examIds = questions.stream()
            .map(Question::getExamId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (examIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        for (Exam e : examRepository.findAllById(examIds)) {
            map.put(e.getExamId(), ExamOriginUtil.originLabel(e));
        }
        return map;
    }

    private QuestionItem toItem(Question q, Map<UUID, String> originByExam) {
        List<Option> options = q.getOptions().stream()
            .sorted(Comparator.comparingInt(QuestionOption::getPosition))
            .map(o -> new Option(
                o.getAnswerId().toString(),
                o.getLabel() != null ? o.getLabel() : String.valueOf((char) ('A' + o.getPosition())),
                o.getStatement()))
            .toList();
        String origin = q.getExamId() != null ? originByExam.getOrDefault(q.getExamId(), "") : "";
        return new QuestionItem(q.getQuestionId().toString(), q.getStatement(),
            q.getSubject(), q.getDifficulty(), origin, options);
    }

    private Result resultOf(DailyChallengeAttempt a) {
        int rank = (int) (attemptRepository
            .countByChallengeDateAndFinishedAtIsNotNullAndScoreGreaterThan(a.getChallengeDate(), a.getScore()) + 1);
        return new Result(a.getCorrectCount(), a.getTotal(), a.getTimeMs(), a.getScore(), rank);
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }

    private LocalDate today() {
        return LocalDate.now(settingsService.getZone());
    }
}
