package com.platform.modules.sections;

import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.sections.dto.SectionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Catálogo de seções de estudo (PD-3) com a marca de disponibilidade: uma seção está disponível
 * quando existe conteúdo de escolha única cujo {@code exam_type} pertence a ela (ex.: ENEM/FUVEST →
 * Vestibular). O seletor da Trilha usa isso para bloquear módulos sem conteúdo.
 */
@Service
@RequiredArgsConstructor
public class SectionService {

    private final QuestionRepository questionRepository;

    @Transactional(readOnly = true)
    public List<SectionResponse> list() {
        Set<String> available = new HashSet<>();
        for (String examType : questionRepository.findDistinctExamTypes()) {
            StudySection s = StudySection.resolve(examType);
            if (s != null) available.add(s.id());
        }
        return Arrays.stream(StudySection.values())
            .map(s -> new SectionResponse(s.id(), s.label(), available.contains(s.id())))
            .toList();
    }
}
