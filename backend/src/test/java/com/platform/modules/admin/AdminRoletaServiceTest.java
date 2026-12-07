package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminRoletaDtos.*;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.entity.RoletaSubjectOverride;
import com.platform.modules.roleta.entity.RoletaTrilha;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.modules.roleta.repository.RoletaTrilhaRepository;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminRoletaServiceTest {

    @Mock RoletaTrilhaRepository trilhaRepository;
    @Mock QuestionRepository questionRepository;
    @Mock RoletaSessionRepository sessionRepository;
    @Mock com.platform.modules.roleta.repository.RoletaSubjectOverrideRepository subjectOverrideRepository;
    @InjectMocks AdminRoletaService service;

    private Question singleQuestion(UUID id) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setQuestionCode("Q-" + id);
        q.setQuestionType("single");
        return q;
    }

    @Test
    void create_tagsMode_normalizesTagsAndPersists() {
        when(trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()).thenReturn(List.of());
        when(trilhaRepository.save(any(RoletaTrilha.class))).thenAnswer(i -> {
            RoletaTrilha t = i.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            return t;
        });

        RoletaTrilhaResponse resp = service.create(new CreateRoletaTrilhaRequest(
            "Cinemática", "🚀", "desc", "EXATAS", "PREMIUM", "TAGS",
            List.of("mecanica", "  ", "cinematica"), null, null));

        ArgumentCaptor<RoletaTrilha> cap = ArgumentCaptor.forClass(RoletaTrilha.class);
        verify(trilhaRepository).save(cap.capture());
        assertThat(cap.getValue().getTags()).containsExactlyInAnyOrder("mecanica", "cinematica");
        assertThat(cap.getValue().getPlanGate()).isEqualTo("PREMIUM");
        assertThat(cap.getValue().getSelectionMode()).isEqualTo("TAGS");
        assertThat(cap.getValue().isActive()).isTrue();
        assertThat(resp.name()).isEqualTo("Cinemática");
    }

    @Test
    void create_tagsMode_emptyTags_throwsBadRequest() {
        assertThatThrownBy(() -> service.create(new CreateRoletaTrilhaRequest(
            "X", null, null, null, "FREE", "TAGS", List.of(), null, null)))
            .isInstanceOf(BusinessException.class);
        verify(trilhaRepository, never()).save(any());
    }

    @Test
    void create_questionsMode_persistsAndValidatesSingleChoice() {
        UUID qId = UUID.randomUUID();
        when(trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()).thenReturn(List.of());
        when(questionRepository.findAllById(any())).thenReturn(List.of(singleQuestion(qId)));
        when(trilhaRepository.save(any(RoletaTrilha.class))).thenAnswer(i -> {
            RoletaTrilha t = i.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            return t;
        });

        service.create(new CreateRoletaTrilhaRequest(
            "Escolhidas", null, null, null, "FREE", "QUESTIONS", null, List.of(qId.toString()), true));

        ArgumentCaptor<RoletaTrilha> cap = ArgumentCaptor.forClass(RoletaTrilha.class);
        verify(trilhaRepository).save(cap.capture());
        assertThat(cap.getValue().getQuestionIds()).containsExactly(qId);
    }

    @Test
    void create_questionsMode_rejectsMultipleChoice() {
        UUID qId = UUID.randomUUID();
        Question multiple = singleQuestion(qId);
        multiple.setQuestionType("multiple");
        when(questionRepository.findAllById(any())).thenReturn(List.of(multiple));

        assertThatThrownBy(() -> service.create(new CreateRoletaTrilhaRequest(
            "X", null, null, null, "FREE", "QUESTIONS", null, List.of(qId.toString()), null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("múltipla");
        verify(trilhaRepository, never()).save(any());
    }

    @Test
    void create_questionsMode_rejectsMissingQuestion() {
        UUID qId = UUID.randomUUID();
        when(questionRepository.findAllById(any())).thenReturn(List.of()); // nenhuma encontrada

        assertThatThrownBy(() -> service.create(new CreateRoletaTrilhaRequest(
            "X", null, null, null, "FREE", "QUESTIONS", null, List.of(qId.toString()), null)))
            .isInstanceOf(BusinessException.class);
        verify(trilhaRepository, never()).save(any());
    }

    @Test
    void update_missing_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(trilhaRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(id, new UpdateRoletaTrilhaRequest(
            "X", null, null, null, "FREE", "TAGS", List.of("t"), null, null, null)))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void delete_existing_removes() {
        UUID id = UUID.randomUUID();
        RoletaTrilha t = RoletaTrilha.builder().id(id).name("X").build();
        when(trilhaRepository.findById(id)).thenReturn(Optional.of(t));

        service.delete(id);

        verify(trilhaRepository).delete(t);
    }

    @Test
    void metrics_zeroFillsRoletasWithoutPlays() {
        UUID id = UUID.randomUUID();
        RoletaTrilha t = RoletaTrilha.builder().id(id).name("Sem jogo").planGate("FREE").active(true).build();
        when(trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()).thenReturn(List.of(t));
        when(sessionRepository.aggregateMetricsByTrilha()).thenReturn(List.of());

        List<RoletaMetricsResponse> metrics = service.metrics();

        assertThat(metrics).hasSize(1);
        assertThat(metrics.get(0).totalPlays()).isZero();
        assertThat(metrics.get(0).avgAccuracy()).isNull();
    }

    @Test
    void metrics_mapsAggregateRows() {
        UUID id = UUID.randomUUID();
        RoletaTrilha t = RoletaTrilha.builder().id(id).name("Jogada").planGate("FREE").active(true).build();
        when(trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()).thenReturn(List.of(t));
        when(sessionRepository.aggregateMetricsByTrilha()).thenReturn(List.<Object[]>of(
            new Object[]{id.toString(), 10L, 4L, 6L, 72.5}));

        List<RoletaMetricsResponse> metrics = service.metrics();

        assertThat(metrics.get(0).totalPlays()).isEqualTo(10);
        assertThat(metrics.get(0).distinctUsers()).isEqualTo(4);
        assertThat(metrics.get(0).finishedPlays()).isEqualTo(6);
        assertThat(metrics.get(0).avgAccuracy()).isEqualTo(72.5);
    }

    @Test
    void upsertSubjectOverride_persistsNameEmojiGate() {
        when(subjectOverrideRepository.findById("Matemática")).thenReturn(Optional.empty());
        when(subjectOverrideRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.upsertSubjectOverride(new UpsertSubjectOverrideRequest(
            "Matemática", "Mat Turbo", "🔢", "desc", "PREMIUM"));

        ArgumentCaptor<RoletaSubjectOverride> cap = ArgumentCaptor.forClass(RoletaSubjectOverride.class);
        verify(subjectOverrideRepository).save(cap.capture());
        assertThat(cap.getValue().getSubject()).isEqualTo("Matemática");
        assertThat(cap.getValue().getName()).isEqualTo("Mat Turbo");
        assertThat(cap.getValue().getPlanGate()).isEqualTo("PREMIUM");
    }

    @Test
    void resetSubjectOverride_deletesWhenPresent() {
        RoletaSubjectOverride ov = RoletaSubjectOverride.builder().subject("Física").build();
        when(subjectOverrideRepository.findById("Física")).thenReturn(Optional.of(ov));

        service.resetSubjectOverride("Física");

        verify(subjectOverrideRepository).delete(ov);
    }

    @Test
    void searchQuestions_filtersSingleChoice() {
        when(questionRepository.searchSingleChoiceForPicker("Física", "", ""))
            .thenReturn(List.of(singleQuestion(UUID.randomUUID())));

        List<RoletaQuestionSearchItem> items = service.searchQuestions("Física", null, null);

        assertThat(items).hasSize(1);
        verify(questionRepository).searchSingleChoiceForPicker("Física", "", "");
    }
}
