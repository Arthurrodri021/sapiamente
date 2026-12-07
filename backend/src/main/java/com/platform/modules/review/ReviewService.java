package com.platform.modules.review;

import com.platform.shared.service.StudyStreakService;
import com.platform.modules.exams.ExamOriginUtil;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.review.dto.*;
import com.platform.modules.review.entity.QuestionReview;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * "Revisar meus erros": fila de repetição espaçada (Leitner). As questões erradas em qualquer fonte
 * (simulado, trilha, desafios) entram via {@link #recordWrong} e voltam pra revisão até serem
 * dominadas. Só a revisão dedicada faz a caixa progredir; errar no jogo normal (re)enfileira.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

    public static final String SRC_SIMULADO = "SIMULADO";
    public static final String SRC_TRILHA   = "TRILHA";
    public static final String SRC_DAILY     = "DAILY";
    public static final String SRC_SURVIVAL  = "SURVIVAL";
    public static final String SRC_MARATHON  = "MARATHON";

    private static final int MAX_BOX = 5;
    // Intervalo (dias) ao ALCANÇAR cada caixa após um acerto na revisão. Índice = caixa (1 não usado).
    private static final int[] BOX_INTERVAL_DAYS = {0, 0, 1, 3, 7, 16};
    private static final int MAX_BATCH = 30;

    private final QuestionReviewRepository repository;
    private final QuestionRepository questionRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final StudyStreakService studyStreakService;

    /**
     * Registra um erro (upsert): a questão volta pra caixa 1, vencida agora. Defensivo — qualquer
     * falha é logada e nunca derruba o fluxo de responder (mesmo espírito do ChallengeProgressService).
     */
    @Transactional
    public void recordWrong(UUID userId, UUID questionId, String source) {
        if (userId == null || questionId == null) return;
        try {
            Instant now = Instant.now();
            QuestionReview r = repository.findByUserIdAndQuestionId(userId, questionId).orElse(null);
            if (r == null) {
                r = QuestionReview.builder()
                    .userId(userId).questionId(questionId)
                    .box(1).nextDueAt(now).wrongCount(1).lastSource(source)
                    .build();
            } else {
                r.setBox(1);
                r.setNextDueAt(now);
                r.setWrongCount(r.getWrongCount() + 1);
                r.setMasteredAt(null);
                r.setLastSource(source);
            }
            repository.save(r);
        } catch (Exception e) {
            log.warn("event=review_record_wrong_failed user_id={} question_id={} error={}",
                userId, questionId, e.getClass().getSimpleName());
        }
    }

    @Transactional(readOnly = true)
    public ReviewSummaryResponse getSummary(String email) {
        UUID uid = userId(email);
        long total = repository.countByUserIdAndMasteredAtIsNull(uid);
        long due = repository.countByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqual(uid, Instant.now());
        return new ReviewSummaryResponse(due, total);
    }

    @Transactional(readOnly = true)
    public ReviewQuestionsResponse getNext(String email, int limit) {
        UUID uid = userId(email);
        int cap = Math.max(1, Math.min(limit, MAX_BATCH));
        List<QuestionReview> due = repository
            .findByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqualOrderByNextDueAtAsc(
                uid, Instant.now(), PageRequest.of(0, cap));
        if (due.isEmpty()) return new ReviewQuestionsResponse(List.of());

        List<UUID> qids = due.stream().map(QuestionReview::getQuestionId).toList();
        Map<UUID, Question> byId = questionRepository.findWithOptionsByIds(qids).stream()
            .collect(Collectors.toMap(Question::getQuestionId, q -> q, (a, b) -> a));

        Set<UUID> examIds = byId.values().stream()
            .map(Question::getExamId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> originByExam = examIds.isEmpty() ? Map.of()
            : examRepository.findAllById(examIds).stream()
                .collect(Collectors.toMap(Exam::getExamId, ExamOriginUtil::originLabel));

        List<ReviewQuestionsResponse.Item> items = new ArrayList<>();
        for (QuestionReview qr : due) {
            Question q = byId.get(qr.getQuestionId());
            if (q == null) continue; // questão removida — ignora silenciosamente
            // guarda null: Map.of() (imutável) lança NPE em getOrDefault(null, ...)
            String origin = q.getExamId() != null ? originByExam.getOrDefault(q.getExamId(), "") : "";
            List<ReviewQuestionsResponse.Option> opts = q.getOptions().stream()
                .map(o -> new ReviewQuestionsResponse.Option(
                    o.getAnswerId().toString(), labelOf(o), o.getStatement()))
                .toList();
            items.add(new ReviewQuestionsResponse.Item(
                q.getQuestionId().toString(), q.getStatement(), q.getSubject(),
                q.getDifficulty(), origin, q.getQuestionType(), opts));
        }
        return new ReviewQuestionsResponse(items);
    }

    @Transactional
    public ReviewAnswerResponse answer(String email, String questionId, SubmitReviewAnswerRequest req) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
        UUID uid = user.getId();
        UUID qid = UUID.fromString(questionId);
        QuestionReview r = repository.findByUserIdAndQuestionId(uid, qid)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Questão não está na sua revisão."));
        Question q = questionRepository.findWithOptionsById(qid)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Questão não encontrada."));

        Set<UUID> selected = parseSelected(req);
        Set<UUID> correctIds = q.getOptions().stream()
            .filter(QuestionOption::isCorrect).map(QuestionOption::getAnswerId).collect(Collectors.toSet());
        boolean isMultiple = "multiple".equals(q.getQuestionType());
        boolean isCorrect = isMultiple
            ? !correctIds.isEmpty() && selected.equals(correctIds)
            : selected.size() == 1 && correctIds.contains(selected.iterator().next());

        Instant now = Instant.now();
        boolean mastered = false;
        if (isCorrect) {
            int newBox = r.getBox() + 1;
            if (newBox > MAX_BOX) {
                r.setBox(MAX_BOX);
                r.setMasteredAt(now);
                mastered = true;
            } else {
                r.setBox(newBox);
                r.setNextDueAt(now.plus(BOX_INTERVAL_DAYS[newBox], ChronoUnit.DAYS));
            }
        } else {
            r.setBox(1);
            r.setNextDueAt(now);
            r.setMasteredAt(null);
        }
        repository.save(r);
        // Ofensiva: responder já conta o dia de estudo (não só ao finalizar a sessão).
        studyStreakService.recordStudy(user);

        String correctOptionId = q.getOptions().stream()
            .filter(QuestionOption::isCorrect).findFirst()
            .map(o -> o.getAnswerId().toString()).orElse(null);
        List<ReviewAnswerResponse.Option> opts = q.getOptions().stream()
            .map(o -> new ReviewAnswerResponse.Option(
                o.getAnswerId().toString(), labelOf(o), o.getStatement(),
                o.isCorrect(), selected.contains(o.getAnswerId()), o.getComment()))
            .toList();
        return new ReviewAnswerResponse(isCorrect, correctOptionId, r.getBox(), mastered, opts);
    }

    private Set<UUID> parseSelected(SubmitReviewAnswerRequest req) {
        Set<UUID> s = new LinkedHashSet<>();
        if (req != null && req.selectedOptionIds() != null) {
            for (String id : req.selectedOptionIds()) {
                if (id != null && !id.isBlank()) s.add(UUID.fromString(id.trim()));
            }
        }
        if (s.isEmpty() && req != null && req.selectedOptionId() != null && !req.selectedOptionId().isBlank()) {
            s.add(UUID.fromString(req.selectedOptionId().trim()));
        }
        if (s.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione ao menos uma alternativa.");
        return s;
    }

    private String labelOf(QuestionOption o) {
        return o.getLabel() != null ? o.getLabel() : String.valueOf((char) ('A' + o.getPosition()));
    }

    private UUID userId(String email) {
        return userRepository.findByEmail(email).map(User::getId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
    }
}
