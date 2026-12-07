package com.platform.modules.exams.scoring.tri;

import com.platform.modules.exams.dto.FinishAttemptResponse.TriAreaScore;
import com.platform.modules.exams.dto.FinishAttemptResponse.TriResult;
import com.platform.modules.exams.entity.ExamAreaEquating;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.ExamAreaEquatingRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TriEnemScoringServiceTest {

    @Mock QuestionTriParamRepository triParamRepository;
    @Mock ExamAreaEquatingRepository equatingRepository;
    @InjectMocks TriEnemScoringService service;

    private Question q(UUID id, String subject, String difficulty) {
        return q(id, subject, difficulty, null);
    }

    private Question q(UUID id, String subject, String difficulty, UUID examId) {
        Question question = new Question();
        question.setQuestionId(id);
        question.setSubject(subject);
        question.setDifficulty(difficulty);
        question.setExamId(examId);
        return question;
    }

    private QuestionTriParam cal(UUID qid, String area) {
        return QuestionTriParam.builder()
            .questionId(qid).a(1.2).b(0.0).c(0.2).dScale(1.0).status("CALIBRATED").area(area).build();
    }

    @Test
    void calibratedItems_sourceCalibrated() {
        UUID a1 = UUID.randomUUID(), a2 = UUID.randomUUID();
        List<Question> questions = List.of(
            q(a1, "Ciências da Natureza", "MEDIUM"), q(a2, "Ciências da Natureza", "HARD"));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of(cal(a1, "CN"), cal(a2, "CN")));

        TriResult r = service.score(questions, Set.of(a1), "ENEM");

        assertThat(r.applied()).isTrue();
        assertThat(r.areas()).hasSize(1);
        assertThat(r.areas().get(0).source()).isEqualTo("CALIBRATED");
        assertThat(r.areas().get(0).itemsUsed()).isEqualTo(2);
    }

    @Test
    void noParams_enem_usesSyntheticByDifficulty() {
        UUID a1 = UUID.randomUUID(), a2 = UUID.randomUUID(), a3 = UUID.randomUUID();
        List<Question> questions = List.of(
            q(a1, "Matemática e suas Tecnologias", "EASY"),
            q(a2, "Matemática e suas Tecnologias", "MEDIUM"),
            q(a3, "Matemática e suas Tecnologias", "HARD"));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of()); // nada calibrado

        TriResult r = service.score(questions, Set.of(a1, a2), "ENEM");

        assertThat(r.applied()).isTrue();
        assertThat(r.areas()).hasSize(1);
        assertThat(r.areas().get(0).area()).isEqualTo("MT");
        assertThat(r.areas().get(0).source()).isEqualTo("SYNTHETIC");
        assertThat(r.areas().get(0).itemsUsed()).isEqualTo(3);
        assertThat(r.areas().get(0).lowPrecision()).isTrue(); // < 5 itens
    }

    @Test
    void noParams_nonEnem_notApplied() {
        List<Question> questions = List.of(q(UUID.randomUUID(), "História", "MEDIUM"));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of());

        TriResult r = service.score(questions, Set.of(), "Regular");

        assertThat(r.applied()).isFalse();
        assertThat(r.areas()).isEmpty();
    }

    @Test
    void mixedCalibratedAndSynthetic_sourceMixed() {
        UUID calId = UUID.randomUUID(), synId = UUID.randomUUID();
        List<Question> questions = List.of(
            q(calId, "Ciências da Natureza", "MEDIUM"), q(synId, "Ciências da Natureza", "EASY"));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of(cal(calId, "CN")));

        TriResult r = service.score(questions, Set.of(calId), "ENEM");

        assertThat(r.applied()).isTrue();
        assertThat(r.areas().get(0).source()).isEqualTo("MIXED");
        assertThat(r.areas().get(0).itemsUsed()).isEqualTo(2);
    }

    @Test
    void emptyExam_returnsNotApplied() {
        TriResult r = service.score(List.of(), Set.of(), "ENEM");
        assertThat(r.applied()).isFalse();
    }

    @Test
    void calibratedWithEquating_appliesLinearTransform() {
        UUID exam = UUID.randomUUID();
        UUID a1 = UUID.randomUUID(), a2 = UUID.randomUUID();
        List<Question> questions = List.of(
            q(a1, "Ciências da Natureza", "MEDIUM", exam), q(a2, "Ciências da Natureza", "HARD", exam));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of(cal(a1, "CN"), cal(a2, "CN")));

        // 1) sem coeficiente → métrica interna (não equalizada)
        when(equatingRepository.findByExamId(exam)).thenReturn(List.of());
        TriAreaScore base = service.score(questions, Set.of(a1), "ENEM").areas().get(0);
        assertThat(base.equalized()).isFalse();

        // 2) com coeficiente → nota = slope·bruta + intercept
        double slope = 0.9126, intercept = 47.17;
        when(equatingRepository.findByExamId(exam))
            .thenReturn(List.of(equating(exam, "CN", slope, intercept)));
        TriAreaScore eq = service.score(questions, Set.of(a1), "ENEM").areas().get(0);

        assertThat(eq.equalized()).isTrue();
        double expected = Math.round((slope * base.score() + intercept) * 10.0) / 10.0;
        assertThat(eq.score()).isCloseTo(expected, within(0.05));
        assertThat(eq.theta()).isEqualTo(base.theta()); // θ não muda; só a escala
    }

    @Test
    void mixedArea_withEquating_isNotEqualized() {
        // Coeficiente foi regredido sobre itens calibrados; área MIXED (com item sintético) NÃO equaliza.
        UUID exam = UUID.randomUUID();
        UUID calId = UUID.randomUUID(), synId = UUID.randomUUID();
        List<Question> questions = List.of(
            q(calId, "Ciências da Natureza", "MEDIUM", exam),
            q(synId, "Ciências da Natureza", "EASY", exam));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of(cal(calId, "CN")));
        when(equatingRepository.findByExamId(exam))
            .thenReturn(List.of(equating(exam, "CN", 0.9126, 47.17)));

        TriAreaScore a = service.score(questions, Set.of(calId), "ENEM").areas().get(0);

        assertThat(a.source()).isEqualTo("MIXED");
        assertThat(a.equalized()).isFalse(); // não equaliza apesar do coeficiente existir (item sintético na área)
    }

    private ExamAreaEquating equating(UUID examId, String area, double slope, double intercept) {
        return ExamAreaEquating.builder()
            .examId(examId).area(area).slope(slope).intercept(intercept).build();
    }
}
