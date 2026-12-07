package com.platform.modules.exams.scoring.tri;

import com.platform.modules.exams.dto.FinishAttemptResponse.TriAreaScore;
import com.platform.modules.exams.dto.FinishAttemptResponse.TriResult;
import com.platform.modules.exams.entity.ExamAreaEquating;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.ExamAreaEquatingRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calcula a nota TRI de uma tentativa, <b>uma escala por área</b> (TRI_REGRAS §4).
 *
 * Hierarquia de parâmetros por item: (1) CALIBRADO via CSV do INEP; (2) na ausência, e só para
 * provas ENEM, parâmetros <b>sintéticos</b> por dificuldade ({@link SyntheticTriParams}). Itens
 * ANULADOS ficam de fora. {@code source} da área indica a procedência (CALIBRATED/SYNTHETIC/MIXED).
 */
@Service
@RequiredArgsConstructor
public class TriEnemScoringService {

    /** Abaixo disto a nota TRI é marcada como baixa precisão (PSD alto) — TRI_REGRAS §2.2. */
    private static final int MIN_ITEMS_FOR_PRECISION = 5;
    /** Área padrão quando não há SG_AREA nem subject reconhecível. */
    private static final String DEFAULT_AREA = "GERAL";

    public static final String SOURCE_CALIBRATED = "CALIBRATED";
    public static final String SOURCE_SYNTHETIC = "SYNTHETIC";
    public static final String SOURCE_MIXED = "MIXED";

    private final QuestionTriParamRepository triParamRepository;
    private final ExamAreaEquatingRepository equatingRepository;

    /** Um item já resolvido para o cálculo, com a marca de procedência (calibrado x sintético). */
    private record ScoredItem(TriItem item, boolean calibrated, double dScale) {}

    /**
     * @param examQuestions      itens da prova
     * @param correctQuestionIds ids das questões acertadas (demais = erro/branco = 0)
     * @param examType           tipo da prova; sintético só se aplica a ENEM
     */
    @Transactional(readOnly = true)
    public TriResult score(List<Question> examQuestions, Set<UUID> correctQuestionIds, String examType) {
        if (examQuestions.isEmpty()) {
            return new TriResult(false, List.of());
        }
        boolean isEnem = "ENEM".equalsIgnoreCase(examType);

        List<UUID> ids = examQuestions.stream().map(Question::getQuestionId).toList();
        Map<UUID, QuestionTriParam> params = triParamRepository.findByQuestionIdIn(ids).stream()
            .collect(Collectors.toMap(QuestionTriParam::getQuestionId, Function.identity(), (a, b) -> a));

        // Coeficientes de equalização por área (uma prova = um exam). Sem eles, a nota fica na
        // métrica interna (500+100·θ) e é rotulada como estimativa não equalizada.
        Map<String, ExamAreaEquating> equatingByArea = loadEquating(examQuestions);

        Map<String, List<ScoredItem>> byArea = new LinkedHashMap<>();
        for (Question q : examQuestions) {
            boolean correct = correctQuestionIds.contains(q.getQuestionId());
            QuestionTriParam p = params.get(q.getQuestionId());
            ItemStatus status = p != null ? parseStatus(p.getStatus()) : null;

            if (status == ItemStatus.ANNULLED) {
                continue; // anulado pelo órgão: fora para todos
            }

            if (p != null && status == ItemStatus.CALIBRATED && validCalibrated(p)) {
                String area = areaOf(p.getArea(), q.getSubject());
                TriItem item = new TriItem(q.getQuestionId().toString(), p.getA(), p.getB(), p.getC(),
                    ItemStatus.CALIBRATED, correct);
                byArea.computeIfAbsent(area, k -> new ArrayList<>()).add(new ScoredItem(item, true, p.getDScale()));
            } else if (isEnem) {
                // Sem parâmetro calibrado válido → sintético por dificuldade (só ENEM).
                String area = areaOf(null, q.getSubject());
                TriItem item = SyntheticTriParams.item(q.getQuestionId().toString(), q.getDifficulty(), correct);
                byArea.computeIfAbsent(area, k -> new ArrayList<>())
                    .add(new ScoredItem(item, false, SyntheticTriParams.D));
            }
            // não-ENEM sem parâmetro: não participa do TRI
        }

        List<TriAreaScore> areas = new ArrayList<>();
        for (Map.Entry<String, List<ScoredItem>> e : byArea.entrySet()) {
            List<ScoredItem> items = e.getValue();
            if (items.isEmpty()) {
                continue;
            }
            double d = items.stream().filter(ScoredItem::calibrated).findFirst()
                .map(ScoredItem::dScale).orElse(SyntheticTriParams.D);
            TriScorer scorer = new TriScorer(QuadratureGrid.enemDefault(), d, EnemScale.enemDefault());
            TriScore s = scorer.score(items.stream().map(ScoredItem::item).toList());

            long calibrated = items.stream().filter(ScoredItem::calibrated).count();
            String source = calibrated == items.size() ? SOURCE_CALIBRATED
                : calibrated == 0 ? SOURCE_SYNTHETIC : SOURCE_MIXED;

            // Equalização: nota_oficial ≈ slope·(500+100·θ) + intercept (spec §4.3). Só quando há
            // coeficiente E a área é 100% calibrada — o coeficiente foi regredido sobre itens
            // calibrados, então em MIXED (com item sintético perturbando o θ) NÃO se equaliza: a nota
            // fica na métrica interna e é rotulada como estimativa (source=MIXED, equalized=false).
            ExamAreaEquating eq = equatingByArea.get(e.getKey());
            boolean equalized = eq != null && calibrated == items.size();
            double score = equalized ? round1(eq.getSlope() * s.score() + eq.getIntercept()) : s.score();

            areas.add(new TriAreaScore(
                e.getKey(), score, round4(s.theta()), round4(s.psd()),
                s.itemsUsed(), items.size(),
                s.itemsUsed() < MIN_ITEMS_FOR_PRECISION, source, equalized));
        }

        return new TriResult(!areas.isEmpty(), areas);
    }

    /** Carrega os coeficientes de equalização da prova (todas as questões de uma tentativa são do mesmo exam). */
    private Map<String, ExamAreaEquating> loadEquating(List<Question> examQuestions) {
        UUID examId = examQuestions.stream().map(Question::getExamId).filter(Objects::nonNull).findFirst().orElse(null);
        if (examId == null) {
            return Map.of();
        }
        return equatingRepository.findByExamId(examId).stream()
            .collect(Collectors.toMap(eq -> eq.getArea() == null ? "" : eq.getArea().trim().toUpperCase(),
                Function.identity(), (a, b) -> a));
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private boolean validCalibrated(QuestionTriParam p) {
        return p.getA() != null && p.getB() != null && p.getC() != null
            && p.getA() > 0 && p.getC() >= 0 && p.getC() < 1;
    }

    /** Área: usa o SG_AREA do parâmetro; senão deriva do subject; senão GERAL. */
    private String areaOf(String paramArea, String subject) {
        if (paramArea != null && !paramArea.isBlank()) {
            return paramArea.trim().toUpperCase();
        }
        String s = subject == null ? "" : subject.toLowerCase();
        if (s.contains("natureza")) return "CN";
        if (s.contains("matem")) return "MT";
        if (s.contains("humana")) return "CH";
        if (s.contains("linguagens") || s.contains("código") || s.contains("codigo")) return "LC";
        return DEFAULT_AREA;
    }

    private ItemStatus parseStatus(String raw) {
        try {
            return ItemStatus.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException e) {
            return ItemStatus.NOT_CALIBRATED;
        }
    }

    private double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
