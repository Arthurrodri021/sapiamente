package com.platform.modules.roleta;

import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.dto.PublicAnswerRequest;
import com.platform.modules.roleta.dto.PublicAnswerResponse;
import com.platform.modules.roleta.dto.PublicTrilhaSubject;
import com.platform.modules.roleta.dto.TrilhaQuestionsResponse;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Roleta guest — amostra pública para visitantes não autenticados. Serve um lote de questões
 * de escolha única (SEM gabarito) e valida cada resposta no servidor. Stateless: não cria sessão,
 * não credita XP/moedas/vidas nem toca em nenhum usuário.
 *
 * <p><b>Vitrine:</b> o visitante só enxerga um subconjunto FIXO e pequeno do acervo
 * ({@link #VITRINE_SIZE} questões publicadas, escolhidas de forma determinística), e o
 * {@link #checkAnswer} só responde para questões dessa vitrine. Antes, o lote era sorteado do acervo
 * inteiro e o /answer devolvia o gabarito de QUALQUER questionId — um oráculo público que permitia
 * colar no simulado/Desafios e extrair o banco de questões inteiro sem login.
 */
@Service
@RequiredArgsConstructor
public class PublicRoletaService {

    private static final int MAX_LIMIT = 20;
    private static final int DEFAULT_LIMIT = 10;

    /** Tamanho da vitrine pública (≥ 2× o lote pedido pelo front, para variar entre visitas). */
    static final int VITRINE_SIZE = 40;
    /** Sal da ordenação determinística: a vitrine é estável enquanto o acervo não muda. */
    private static final String VITRINE_SALT = "sapiamente-vitrine-v1:";
    private static final long VITRINE_TTL_MS = 10 * 60 * 1000L;

    private record Vitrine(List<UUID> ids, Set<UUID> idSet, long builtAtMs) {}

    private volatile Vitrine vitrine;

    private final QuestionRepository questionRepository;
    private final ExamRepository examRepository;

    /** Disciplinas com amostra pública disponível — seleção de trilha do visitante sem login. */
    @Transactional(readOnly = true)
    public List<PublicTrilhaSubject> getSubjects() {
        List<PublicTrilhaSubject> result = new ArrayList<>();
        for (String subject : questionRepository.findPublishedDistinctSubjects()) {
            long count = questionRepository.countPublishedBySubject(subject);
            if (count <= 0) continue;
            String[] meta = RoletaService.subjectMeta(subject);
            result.add(new PublicTrilhaSubject(subject, meta[0], meta[1], meta[2], count));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public TrilhaQuestionsResponse getGuestQuestions(int limit) {
        int n = Math.max(1, Math.min(limit <= 0 ? DEFAULT_LIMIT : limit, MAX_LIMIT));

        List<UUID> ids = new ArrayList<>(currentVitrine().ids());
        Collections.shuffle(ids);
        List<UUID> subset = ids.stream().limit(n).toList();

        if (subset.isEmpty()) {
            return new TrilhaQuestionsResponse("guest", List.of());
        }

        List<Question> questions = questionRepository.findWithOptionsByIds(subset).stream()
            .filter(q -> q.getStatement() != null && !q.getOptions().isEmpty())
            .toList();
        Map<UUID, String> originByExam = originMap(questions);

        List<TrilhaQuestionsResponse.RoletaQuestionItem> items = new ArrayList<>(
            questions.stream().map(q -> toItem(q, originByExam)).toList());
        Collections.shuffle(items);

        return new TrilhaQuestionsResponse("guest", items);
    }

    /** Vitrine em cache (TTL curto): evita varrer todos os ids a cada visitante. */
    private Vitrine currentVitrine() {
        Vitrine v = vitrine;
        long now = System.currentTimeMillis();
        if (v == null || now - v.builtAtMs() > VITRINE_TTL_MS) {
            v = buildVitrine(now);
            vitrine = v;
        }
        return v;
    }

    private Vitrine buildVitrine(long now) {
        List<UUID> ids = questionRepository.findPublishedSingleChoiceIds().stream()
            .filter(Objects::nonNull)
            .distinct()
            .sorted(java.util.Comparator.comparing(PublicRoletaService::vitrineRank))
            .limit(VITRINE_SIZE)
            .toList();
        return new Vitrine(ids, Set.copyOf(ids), now);
    }

    /** Chave de ordenação estável e não óbvia (não é a ordem de inserção nem a do UUID). */
    private static String vitrineRank(UUID id) {
        return UUID.nameUUIDFromBytes((VITRINE_SALT + id).getBytes(java.nio.charset.StandardCharsets.UTF_8))
            .toString();
    }

    private Map<UUID, String> originMap(List<Question> questions) {
        Set<UUID> examIds = questions.stream()
            .map(Question::getExamId).filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (examIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        for (Exam e : examRepository.findAllById(examIds)) {
            map.put(e.getExamId(), com.platform.modules.exams.ExamOriginUtil.originLabel(e));
        }
        return map;
    }

    @Transactional(readOnly = true)
    public PublicAnswerResponse checkAnswer(PublicAnswerRequest req) {
        if (req == null || req.questionId() == null || req.selectedOptionId() == null) {
            throw BusinessException.badRequest("Resposta inválida.");
        }
        UUID questionId = parseUuid(req.questionId(), "Questão");
        UUID optionId = parseUuid(req.selectedOptionId(), "Alternativa");

        // Só questões da vitrine (todas de provas PUBLISHED). Qualquer outro id — de um simulado em
        // andamento, do Desafio do Dia, de prova em DRAFT — recebe o mesmo 404 de "inexistente".
        if (!currentVitrine().idSet().contains(questionId)) {
            throw BusinessException.notFound("Questão");
        }

        Question question = questionRepository.findWithOptionsById(questionId)
            .orElseThrow(() -> BusinessException.notFound("Questão"));

        boolean correct = question.getOptions().stream()
            .filter(o -> o.getAnswerId().equals(optionId))
            .findFirst()
            .map(QuestionOption::isCorrect)
            .orElse(false);

        String correctOptionId = question.getOptions().stream()
            .filter(QuestionOption::isCorrect)
            .findFirst()
            .map(o -> o.getAnswerId().toString())
            .orElse(null);

        return new PublicAnswerResponse(correct, correctOptionId);
    }

    private TrilhaQuestionsResponse.RoletaQuestionItem toItem(Question q, Map<UUID, String> originByExam) {
        List<TrilhaQuestionsResponse.OptionItem> opts = q.getOptions().stream()
            .map(o -> {
                String label = (o.getLabel() != null && !o.getLabel().isBlank())
                    ? o.getLabel()
                    : String.valueOf((char) ('A' + o.getPosition()));
                return new TrilhaQuestionsResponse.OptionItem(
                    o.getAnswerId().toString(), label, o.getStatement());
            })
            .toList();
        return new TrilhaQuestionsResponse.RoletaQuestionItem(
            q.getQuestionId().toString(), q.getStatement(), q.getSubject(),
            q.getDifficulty() != null ? q.getDifficulty() : "MEDIUM",
            q.getExamId() != null ? originByExam.getOrDefault(q.getExamId(), "") : "", opts);
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest(field + " inválida.");
        }
    }
}
