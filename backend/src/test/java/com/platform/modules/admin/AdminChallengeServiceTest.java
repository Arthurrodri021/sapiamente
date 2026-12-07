package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminChallengeDtos.ChallengeResponse;
import com.platform.modules.admin.dto.AdminChallengeDtos.CreateChallengeRequest;
import com.platform.modules.admin.dto.AdminChallengeDtos.UpdateChallengeRequest;
import com.platform.modules.challenges.ChallengeRepository;
import com.platform.modules.challenges.entity.Challenge;
import com.platform.shared.exception.BusinessException;
import com.platform.modules.exams.repository.QuestionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminChallengeServiceTest {

    @Mock ChallengeRepository challengeRepository;
    @Mock QuestionRepository questionRepository;
    @InjectMocks AdminChallengeService service;

    private CreateChallengeRequest validCreate(String code) {
        return new CreateChallengeRequest(code, "Responda 10", "descricao",
            "daily", "answer_questions", 10, null, 50, 20, null, null, null);
    }

    @Test
    void create_normalizesCodeAndPersists() {
        when(challengeRepository.existsByCode("META10")).thenReturn(false);
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        ChallengeResponse resp = service.create(new CreateChallengeRequest(
            "  meta10 ", "Responda 10", null, "DAILY", "ANSWER_QUESTIONS", 10, null, 50, 20, null, null, null));

        ArgumentCaptor<Challenge> captor = ArgumentCaptor.forClass(Challenge.class);
        verify(challengeRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("META10");
        assertThat(captor.getValue().getScope()).isEqualTo("DAILY");
        assertThat(captor.getValue().getGoalType()).isEqualTo("ANSWER_QUESTIONS");
        assertThat(captor.getValue().isActive()).isTrue();
        assertThat(resp.code()).isEqualTo("META10");
    }

    @Test
    void create_normalizesLowercaseScopeAndGoal() {
        when(challengeRepository.existsByCode("META10")).thenReturn(false);
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        service.create(validCreate("META10"));

        ArgumentCaptor<Challenge> captor = ArgumentCaptor.forClass(Challenge.class);
        verify(challengeRepository).save(captor.capture());
        assertThat(captor.getValue().getScope()).isEqualTo("DAILY");
        assertThat(captor.getValue().getGoalType()).isEqualTo("ANSWER_QUESTIONS");
    }

    @Test
    void create_duplicateCode_throwsConflict() {
        when(challengeRepository.existsByCode("META10")).thenReturn(true);

        assertThatThrownBy(() -> service.create(validCreate("meta10")))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("META10");
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void create_invalidScope_throwsBadRequest() {
        when(challengeRepository.existsByCode(any())).thenReturn(false);

        assertThatThrownBy(() -> service.create(new CreateChallengeRequest(
            "META10", "t", null, "MONTHLY", "ANSWER_QUESTIONS", 10, null, 0, 0, null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Escopo");
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void create_invalidGoalType_throwsBadRequest() {
        when(challengeRepository.existsByCode(any())).thenReturn(false);

        assertThatThrownBy(() -> service.create(new CreateChallengeRequest(
            "META10", "t", null, "DAILY", "FLY_TO_MOON", 10, null, 0, 0, null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("meta");
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void create_endsBeforeStarts_throwsBadRequest() {
        when(challengeRepository.existsByCode(any())).thenReturn(false);

        assertThatThrownBy(() -> service.create(new CreateChallengeRequest(
            "META10", "t", null, "DAILY", "ANSWER_QUESTIONS", 10, null, 0, 0,
            LocalDate.now().plusDays(5), LocalDate.now(), null)))
            .isInstanceOf(BusinessException.class);
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void update_existing_mutatesAndSaves() {
        UUID id = UUID.randomUUID();
        Challenge existing = Challenge.builder().id(id).code("OLD").title("old")
            .scope("DAILY").goalType("ANSWER_QUESTIONS").goalTarget(5).build();
        when(challengeRepository.findById(id)).thenReturn(Optional.of(existing));
        when(challengeRepository.existsByCodeAndIdNot("NEW", id)).thenReturn(false);
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        ChallengeResponse resp = service.update(id, new UpdateChallengeRequest(
            "new", "Novo título", "d", "WEEKLY", "FINISH_SIMULADO", 3, null, 100, 40, null, null, false));

        assertThat(existing.getCode()).isEqualTo("NEW");
        assertThat(existing.getScope()).isEqualTo("WEEKLY");
        assertThat(existing.getGoalType()).isEqualTo("FINISH_SIMULADO");
        assertThat(existing.isActive()).isFalse();
        assertThat(resp.title()).isEqualTo("Novo título");
    }

    @Test
    void update_duplicateCodeOnOther_throwsConflict() {
        UUID id = UUID.randomUUID();
        Challenge existing = Challenge.builder().id(id).code("OLD").build();
        when(challengeRepository.findById(id)).thenReturn(Optional.of(existing));
        when(challengeRepository.existsByCodeAndIdNot("DUP", id)).thenReturn(true);

        assertThatThrownBy(() -> service.update(id, new UpdateChallengeRequest(
            "dup", "t", null, "DAILY", "ANSWER_QUESTIONS", 1, null, 0, 0, null, null, null)))
            .isInstanceOf(BusinessException.class);
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void update_missing_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(challengeRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(id, new UpdateChallengeRequest(
            "X", "t", null, "DAILY", "ANSWER_QUESTIONS", 1, null, 0, 0, null, null, null)))
            .isInstanceOf(BusinessException.class);
        verify(challengeRepository, never()).save(any());
    }

    @Test
    void delete_missing_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(challengeRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(id)).isInstanceOf(BusinessException.class);
        verify(challengeRepository, never()).delete(any());
    }

    @Test
    void delete_existing_removes() {
        UUID id = UUID.randomUUID();
        Challenge c = Challenge.builder().id(id).code("X").build();
        when(challengeRepository.findById(id)).thenReturn(Optional.of(c));

        service.delete(id);

        verify(challengeRepository).delete(c);
    }

    @Test
    void list_activeFilter_delegatesToRepo() {
        when(challengeRepository.findByActiveOrderByCreatedAtDesc(true)).thenReturn(List.of());
        service.list(true);
        verify(challengeRepository).findByActiveOrderByCreatedAtDesc(true);

        when(challengeRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        service.list(null);
        verify(challengeRepository).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void create_contentFilter_keptForQuestionGoal() {
        when(challengeRepository.existsByCode("META10")).thenReturn(false);
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        ChallengeResponse resp = service.create(new CreateChallengeRequest(
            "META10", "Responda 10 de Matemática", null, "DAILY", "ANSWER_QUESTIONS", 10,
            " Matemática ", 50, 20, null, null, null));

        ArgumentCaptor<Challenge> captor = ArgumentCaptor.forClass(Challenge.class);
        verify(challengeRepository).save(captor.capture());
        assertThat(captor.getValue().getContentFilter()).isEqualTo("Matemática"); // trim aplicado
        assertThat(resp.contentFilter()).isEqualTo("Matemática");
    }

    @Test
    void create_contentFilter_clearedForNonQuestionGoal() {
        // FINISH_SIMULADO é agnóstico de conteúdo → filtro é descartado (null).
        when(challengeRepository.existsByCode("META10")).thenReturn(false);
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        service.create(new CreateChallengeRequest(
            "META10", "Finalizar simulado", null, "DAILY", "FINISH_SIMULADO", 1,
            "Matemática", 50, 20, null, null, null));

        ArgumentCaptor<Challenge> captor = ArgumentCaptor.forClass(Challenge.class);
        verify(challengeRepository).save(captor.capture());
        assertThat(captor.getValue().getContentFilter()).isNull();
    }

    @Test
    void availableSubjects_sortedAndCleaned() {
        when(questionRepository.findDistinctSubjects())
            .thenReturn(List.of("Matemática", "Biologia", "  ", "Física"));

        List<String> subjects = service.availableSubjects();

        assertThat(subjects).containsExactly("Biologia", "Física", "Matemática"); // sem brancos, ordenado
    }

    @Test
    void setActive_togglesAndSaves() {
        UUID id = UUID.randomUUID();
        Challenge c = Challenge.builder().id(id).code("X").active(true).build();
        when(challengeRepository.findById(id)).thenReturn(Optional.of(c));
        when(challengeRepository.save(any(Challenge.class))).thenAnswer(i -> {
            Challenge entity = i.getArgument(0);
            if (entity.getId() == null) entity.setId(UUID.randomUUID());
            return entity;
        });

        ChallengeResponse resp = service.setActive(id, false);

        assertThat(c.isActive()).isFalse();
        assertThat(resp.active()).isFalse();
    }
}
