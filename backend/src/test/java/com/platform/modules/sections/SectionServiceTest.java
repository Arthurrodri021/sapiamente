package com.platform.modules.sections;

import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.sections.dto.SectionResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SectionServiceTest {

    @Mock QuestionRepository questionRepository;
    @InjectMocks SectionService sectionService;

    @Test
    void list_marcaDisponibilidadePorConteudo() {
        // Só há conteúdo de ENEM/FUVEST → apenas Vestibular disponível; demais bloqueadas.
        when(questionRepository.findDistinctExamTypes()).thenReturn(List.of("ENEM", "FUVEST"));

        List<SectionResponse> sections = sectionService.list();

        assertThat(sections).extracting(SectionResponse::id)
            .containsExactly("VESTIBULAR", "CONCURSO", "OAB", "RESIDENCIA");
        assertThat(sections).filteredOn(SectionResponse::available).extracting(SectionResponse::id)
            .containsExactly("VESTIBULAR");
        assertThat(sections).filteredOn(s -> !s.available()).extracting(SectionResponse::id)
            .containsExactly("CONCURSO", "OAB", "RESIDENCIA");
    }

    @Test
    void list_semConteudo_tudoBloqueado() {
        when(questionRepository.findDistinctExamTypes()).thenReturn(List.of());

        assertThat(sectionService.list()).noneMatch(SectionResponse::available);
    }
}
