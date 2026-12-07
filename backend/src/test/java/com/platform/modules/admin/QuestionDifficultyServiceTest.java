package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminTriDtos.DifficultyRecalcResponse;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionDifficultyServiceTest {

    @Mock QuestionTriParamRepository triParamRepository;
    @Mock QuestionRepository questionRepository;
    @InjectMocks QuestionDifficultyService service;

    private QuestionTriParam param(UUID id, String area, double b) {
        QuestionTriParam p = new QuestionTriParam();
        p.setQuestionId(id);
        p.setArea(area);
        p.setB(b);
        p.setStatus("CALIBRATED");
        return p;
    }

    private Question question(UUID id, String difficulty) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setDifficulty(difficulty);
        return q;
    }

    @Test
    void tercile_matchesPostgresNtile_remainderGoesToFirstGroups() {
        // n=7 → grupos 3/2/2 ; n=8 → 3/3/2 ; n=9 → 3/3/3
        assertThat(List.of(0, 1, 2, 3, 4, 5, 6).stream().map(i -> QuestionDifficultyService.tercile(i, 7)))
            .containsExactly(0, 0, 0, 1, 1, 2, 2);
        assertThat(List.of(0, 1, 2, 3, 4, 5, 6, 7).stream().map(i -> QuestionDifficultyService.tercile(i, 8)))
            .containsExactly(0, 0, 0, 1, 1, 1, 2, 2);
        assertThat(QuestionDifficultyService.tercile(8, 9)).isEqualTo(2);
    }

    @Test
    void recalculate_splitsEachAreaInThirdsByB_andSavesOnlyChanged() {
        List<QuestionTriParam> params = new ArrayList<>();
        List<Question> questions = new ArrayList<>();
        // MT: 6 itens com b crescente, todos MEDIUM hoje.
        double[] mtB = {2.5, 0.1, 1.9, 3.0, 0.4, 1.2};
        UUID[] mtIds = new UUID[6];
        for (int i = 0; i < 6; i++) {
            mtIds[i] = UUID.randomUUID();
            params.add(param(mtIds[i], "MT", mtB[i]));
            questions.add(question(mtIds[i], "MEDIUM"));
        }
        // LC: 3 itens; o mais fácil já está EASY (não deve ser salvo).
        UUID lcEasy = UUID.randomUUID(), lcMid = UUID.randomUUID(), lcHard = UUID.randomUUID();
        params.add(param(lcEasy, "LC", -1.0));
        params.add(param(lcMid, "LC", 0.5));
        params.add(param(lcHard, "LC", 2.0));
        questions.add(question(lcEasy, "EASY"));
        questions.add(question(lcMid, "MEDIUM"));
        questions.add(question(lcHard, "MEDIUM"));

        when(triParamRepository.findByStatus("CALIBRATED")).thenReturn(params);
        when(questionRepository.findAllById(any())).thenReturn(questions);

        DifficultyRecalcResponse r = service.recalculateFromTri();

        Map<UUID, String> byId = questions.stream()
            .collect(Collectors.toMap(Question::getQuestionId, Question::getDifficulty));
        // MT ordenado por b: 0.1, 0.4 | 1.2, 1.9 | 2.5, 3.0
        assertThat(byId.get(mtIds[1])).isEqualTo("EASY");
        assertThat(byId.get(mtIds[4])).isEqualTo("EASY");
        assertThat(byId.get(mtIds[5])).isEqualTo("MEDIUM");
        assertThat(byId.get(mtIds[2])).isEqualTo("MEDIUM");
        assertThat(byId.get(mtIds[0])).isEqualTo("HARD");
        assertThat(byId.get(mtIds[3])).isEqualTo("HARD");
        assertThat(byId.get(lcHard)).isEqualTo("HARD");

        assertThat(r.calibrated()).isEqualTo(9);
        // MT: 4 mudaram (2 EASY + 2 HARD); LC: só o difícil mudou.
        assertThat(r.changed()).isEqualTo(5);
        assertThat(r.areas()).extracting(DifficultyRecalcResponse.AreaDifficulty::area).containsExactly("LC", "MT");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Question>> saved = ArgumentCaptor.forClass(List.class);
        verify(questionRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(5).doesNotContain(questions.get(6));
    }

    @Test
    void recalculate_ignoresItemsWithoutBOrArea() {
        UUID ok = UUID.randomUUID(), noB = UUID.randomUUID();
        QuestionTriParam withoutB = param(noB, "CH", 0);
        withoutB.setB(null);
        when(triParamRepository.findByStatus("CALIBRATED")).thenReturn(List.of(param(ok, "CH", 1.0), withoutB));
        when(questionRepository.findAllById(any())).thenReturn(List.of(question(ok, "MEDIUM")));

        DifficultyRecalcResponse r = service.recalculateFromTri();

        assertThat(r.calibrated()).isEqualTo(1);
    }
}
