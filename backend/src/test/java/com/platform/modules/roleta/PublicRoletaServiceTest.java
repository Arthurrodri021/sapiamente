package com.platform.modules.roleta;

import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.dto.PublicAnswerRequest;
import com.platform.modules.roleta.dto.PublicAnswerResponse;
import com.platform.modules.roleta.dto.TrilhaQuestionsResponse;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicRoletaServiceTest {

    @Mock QuestionRepository questionRepository;
    @Mock com.platform.modules.exams.repository.ExamRepository examRepository;

    private PublicRoletaService service() {
        return new PublicRoletaService(questionRepository, examRepository);
    }

    private Question question(UUID id, UUID correctId, UUID wrongId) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setStatement("Enunciado");
        q.setSubject("Matemática");
        q.setDifficulty("MEDIUM");
        QuestionOption correct = new QuestionOption();
        correct.setAnswerId(correctId);
        correct.setStatement("Certa");
        correct.setCorrect(true);
        correct.setPosition(0);
        QuestionOption wrong = new QuestionOption();
        wrong.setAnswerId(wrongId);
        wrong.setStatement("Errada");
        wrong.setCorrect(false);
        wrong.setPosition(1);
        q.getOptions().add(correct);
        q.getOptions().add(wrong);
        return q;
    }

    @Test
    void getGuestQuestions_respeitaLimite_eNaoExpoeGabarito() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) ids.add(UUID.randomUUID());
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(ids);
        when(questionRepository.findWithOptionsByIds(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            var subset = (List<UUID>) new ArrayList<>((java.util.Collection<UUID>) inv.getArgument(0));
            return subset.stream()
                .map(id -> question(id, UUID.randomUUID(), UUID.randomUUID()))
                .toList();
        });

        TrilhaQuestionsResponse res = service().getGuestQuestions(10);

        assertThat(res.questions()).hasSize(10);
        // A DTO pública não tem campo de "correto" — só id/label/text.
        var opt = res.questions().get(0).options().get(0);
        assertThat(opt.id()).isNotBlank();
        assertThat(opt.text()).isNotBlank();
    }

    @Test
    void getGuestQuestions_poolVazio_retornaListaVazia() {
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of());
        TrilhaQuestionsResponse res = service().getGuestQuestions(10);
        assertThat(res.questions()).isEmpty();
    }

    @Test
    void checkAnswer_correta_retornaTrue() {
        UUID qId = UUID.randomUUID();
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(qId));
        UUID correctId = UUID.randomUUID();
        UUID wrongId = UUID.randomUUID();
        when(questionRepository.findWithOptionsById(qId))
            .thenReturn(Optional.of(question(qId, correctId, wrongId)));

        PublicAnswerResponse res = service().checkAnswer(
            new PublicAnswerRequest(qId.toString(), correctId.toString()));

        assertThat(res.correct()).isTrue();
        assertThat(res.correctOptionId()).isEqualTo(correctId.toString());
    }

    @Test
    void checkAnswer_errada_retornaFalseComGabarito() {
        UUID qId = UUID.randomUUID();
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(qId));
        UUID correctId = UUID.randomUUID();
        UUID wrongId = UUID.randomUUID();
        when(questionRepository.findWithOptionsById(qId))
            .thenReturn(Optional.of(question(qId, correctId, wrongId)));

        PublicAnswerResponse res = service().checkAnswer(
            new PublicAnswerRequest(qId.toString(), wrongId.toString()));

        assertThat(res.correct()).isFalse();
        assertThat(res.correctOptionId()).isEqualTo(correctId.toString());
    }

    @Test
    void checkAnswer_uuidInvalido_lancaBadRequest() {
        assertThatThrownBy(() -> service().checkAnswer(new PublicAnswerRequest("nao-uuid", "x")))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void checkAnswer_questaoInexistente_lancaNotFound() {
        UUID qId = UUID.randomUUID();
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(qId));
        when(questionRepository.findWithOptionsById(qId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().checkAnswer(
            new PublicAnswerRequest(qId.toString(), UUID.randomUUID().toString())))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void getSubjects_mapeiaMetaEContagem_eIgnoraDisciplinaSemQuestao() {
        // "Matemática..." tem meta cadastrada em RoletaService.TRILHA_META; "Vazia" não tem questões.
        when(questionRepository.findPublishedDistinctSubjects())
            .thenReturn(List.of("Matemática e suas Tecnologias", "Vazia"));
        when(questionRepository.countPublishedBySubject("Matemática e suas Tecnologias")).thenReturn(7L);
        when(questionRepository.countPublishedBySubject("Vazia")).thenReturn(0L);

        var subjects = service().getSubjects();

        // Disciplina sem questão (count 0) é descartada.
        assertThat(subjects).hasSize(1);
        var mat = subjects.get(0);
        assertThat(mat.subject()).isEqualTo("Matemática e suas Tecnologias");
        assertThat(mat.questionCount()).isEqualTo(7L);
        // name/description/emoji vêm da fonte única RoletaService.subjectMeta.
        String[] meta = RoletaService.subjectMeta("Matemática e suas Tecnologias");
        assertThat(mat.name()).isEqualTo(meta[0]);
        assertThat(mat.description()).isEqualTo(meta[1]);
        assertThat(mat.emoji()).isEqualTo(meta[2]);
    }

    @Test
    void checkAnswer_questaoForaDaVitrine_lanca404_semConsultarGabarito() {
        // Ex.: questionId de um simulado em andamento ou de prova DRAFT — não é oráculo público.
        UUID vitrineId = UUID.randomUUID();
        UUID outraId = UUID.randomUUID();
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(List.of(vitrineId));

        assertThatThrownBy(() -> service().checkAnswer(
            new PublicAnswerRequest(outraId.toString(), UUID.randomUUID().toString())))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(questionRepository, never()).findWithOptionsById(any());
    }

    @Test
    void vitrine_ehLimitadaEDeterministica_eOLoteSoSaiDela() {
        List<UUID> acervo = new ArrayList<>();
        for (int i = 0; i < 200; i++) acervo.add(UUID.randomUUID());
        when(questionRepository.findPublishedSingleChoiceIds()).thenReturn(acervo);
        when(questionRepository.findWithOptionsByIds(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            var subset = new ArrayList<>((java.util.Collection<UUID>) inv.getArgument(0));
            return subset.stream().map(id -> question(id, UUID.randomUUID(), UUID.randomUUID())).toList();
        });

        // Muitas "visitas" de instâncias diferentes: a união nunca passa do tamanho da vitrine,
        // e duas instâncias escolhem a MESMA vitrine (ordenação determinística).
        java.util.Set<UUID> vistos = new java.util.HashSet<>();
        for (int i = 0; i < 30; i++) {
            service().getGuestQuestions(20).questions().forEach(q -> vistos.add(UUID.fromString(q.id())));
        }
        assertThat(vistos).hasSizeLessThanOrEqualTo(PublicRoletaService.VITRINE_SIZE);
        assertThat(acervo).containsAll(vistos);
    }
}
