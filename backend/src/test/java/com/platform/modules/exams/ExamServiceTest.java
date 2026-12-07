package com.platform.modules.exams;

import com.platform.modules.exams.dto.ExamListResponse;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExamServiceTest {

    @Mock ExamRepository examRepository;
    @Mock QuestionRepository questionRepository;
    @Mock UserRepository userRepository;
    @Mock PlanResolverService planResolver;
    @Mock SettingsService settingsService;
    @Mock UserPreferencesRepository userPreferencesRepository;
    @InjectMocks ExamService examService;

    private Exam exam(UUID id, String name, Integer year, String type, Integer duration) {
        Exam e = new Exam();
        e.setExamId(id);
        e.setExamCode("CODE-" + name);
        e.setName(name);
        e.setYear(year);
        e.setExamType(type);
        e.setDuration(duration);
        return e;
    }

    @Test
    void listExams_mapsEntitiesAndPaginationStructure() {
        UUID examId = UUID.randomUUID();
        when(examRepository.findByStatus("PUBLISHED", PageRequest.of(0, 20)))
            .thenReturn(new PageImpl<>(List.of(exam(examId, "ENEM", 2025, "ENEM", 120)),
                PageRequest.of(0, 20), 1));
        when(questionRepository.countByExamId(examId)).thenReturn(45L);

        ExamListResponse response = examService.listExams(0, 20, "ana@x.com");

        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(20);
        assertThat(response.totalItems()).isEqualTo(1);
        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).id()).isEqualTo(examId.toString());
        assertThat(response.items().get(0).totalQuestions()).isEqualTo(45);
        assertThat(response.items().get(0).examType()).isEqualTo("ENEM");
        // ENEM → seção Vestibular; sem preferência → filtro "Tipo" começa em "todas".
        assertThat(response.items().get(0).section()).isEqualTo("VESTIBULAR");
        assertThat(response.userSectionId()).isEmpty();
    }

    @Test
    void listExams_missingTypeAndDuration_useSafeDefaults() {
        UUID examId = UUID.randomUUID();
        when(examRepository.findByStatus("PUBLISHED", PageRequest.of(0, 10)))
            .thenReturn(new PageImpl<>(List.of(exam(examId, "Simulado", null, null, null)),
                PageRequest.of(0, 10), 1));
        when(questionRepository.countByExamId(examId)).thenReturn(0L);

        ExamListResponse response = examService.listExams(0, 10, "ana@x.com");

        assertThat(response.items().get(0).examType()).isEqualTo("CUSTOM");
        assertThat(response.items().get(0).durationMinutes()).isZero();
    }
}
