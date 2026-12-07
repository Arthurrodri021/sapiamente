package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminTriDtos.DifficultyRecalcResponse;
import com.platform.modules.admin.dto.AdminTriDtos.DifficultyRecalcResponse.AreaDifficulty;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import com.platform.modules.exams.scoring.tri.ItemStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dificuldade das questões a partir da TRI oficial (parâmetro {@code b} do INEP), em <b>terços por
 * área</b>: dentro de cada área (LC, CH, CN, MT), o 1/3 dos itens calibrados com menor {@code b} vira
 * EASY, o do meio MEDIUM e o 1/3 com maior {@code b} HARD — mesma regra do {@code ntile(3)} da V94.
 * Itens sem parâmetro calibrado mantêm a dificuldade que tinham (do JSON/revisão).
 *
 * <p>Roda após cada import de parâmetros TRI e pelo botão do admin. A correção TRI da nota não
 * muda (usa os parâmetros calibrados); a dificuldade afeta a Trilha adaptativa, filtros e o
 * desempenho por dificuldade.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionDifficultyService {

    static final String EASY = "EASY";
    static final String MEDIUM = "MEDIUM";
    static final String HARD = "HARD";

    private final QuestionTriParamRepository triParamRepository;
    private final QuestionRepository questionRepository;

    @Transactional
    public DifficultyRecalcResponse recalculateFromTri() {
        Map<String, List<QuestionTriParam>> byArea = triParamRepository
            .findByStatus(ItemStatus.CALIBRATED.name()).stream()
            .filter(p -> p.getB() != null && p.getArea() != null && !p.getArea().isBlank())
            .collect(Collectors.groupingBy(QuestionTriParam::getArea, TreeMap::new, Collectors.toList()));

        Map<UUID, String> target = new HashMap<>();
        List<AreaDifficulty> areas = new ArrayList<>();
        for (var entry : byArea.entrySet()) {
            List<QuestionTriParam> items = new ArrayList<>(entry.getValue());
            items.sort(Comparator.comparingDouble(QuestionTriParam::getB)
                .thenComparing(p -> p.getQuestionId().toString()));
            int[] counts = new int[3];
            for (int i = 0; i < items.size(); i++) {
                int bucket = tercile(i, items.size());
                counts[bucket]++;
                target.put(items.get(i).getQuestionId(), bucket == 0 ? EASY : bucket == 1 ? MEDIUM : HARD);
            }
            areas.add(new AreaDifficulty(entry.getKey(), items.size(), counts[0], counts[1], counts[2]));
        }

        Map<UUID, Question> questions = questionRepository.findAllById(target.keySet()).stream()
            .collect(Collectors.toMap(Question::getQuestionId, Function.identity()));
        List<Question> changed = new ArrayList<>();
        target.forEach((id, difficulty) -> {
            Question q = questions.get(id);
            if (q != null && !difficulty.equalsIgnoreCase(q.getDifficulty())) {
                q.setDifficulty(difficulty);
                changed.add(q);
            }
        });
        questionRepository.saveAll(changed);

        log.info("event=difficulty_recalculated calibrated={} changed={} areas={}",
            target.size(), changed.size(), areas);
        return new DifficultyRecalcResponse(target.size(), changed.size(), areas);
    }

    /**
     * Grupo (0 fácil, 1 médio, 2 difícil) da posição {@code i} entre {@code n} itens ordenados — como
     * o {@code ntile(3)} do Postgres: as sobras vão para os primeiros grupos.
     */
    static int tercile(int i, int n) {
        int base = n / 3;
        int rem = n % 3;
        int size0 = base + (rem > 0 ? 1 : 0);
        int size1 = base + (rem > 1 ? 1 : 0);
        if (i < size0) return 0;
        if (i < size0 + size1) return 1;
        return 2;
    }
}
