package com.platform.modules.exams;

import com.platform.modules.exams.dto.ExamListResponse;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.sections.StudySection;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ExamService {

    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final PlanResolverService planResolver;
    private final SettingsService settingsService;
    private final UserPreferencesRepository userPreferencesRepository;

    @Transactional(readOnly = true)
    public ExamListResponse listExams(int page, int size, String userEmail) {
        // Custo por simulado: Premium = 0 (grátis); Free = custo configurável.
        var userOpt = userRepository.findByEmail(userEmail);
        boolean premium = userOpt.map(u -> planResolver.isPremium(u.getId())).orElse(false);
        int coinCost = premium ? 0 : settingsService.getInt(SettingKeys.SIMULADO_FREE_COST_COINS, 150);

        // Seção (módulo) atual do usuário → pré-seleciona o filtro "Tipo" no front.
        String userSectionId = userOpt
            .flatMap(u -> userPreferencesRepository.findById(u.getId()))
            .map(UserPreferences::getPreferredExamType)
            .map(StudySection::resolve)
            .map(s -> s != null ? s.id() : "")
            .orElse("");

        // Só provas publicadas são visíveis ao aluno; rascunhos/agendadas ficam ocultos.
        Page<Exam> examsPage = examRepository.findByStatus("PUBLISHED", PageRequest.of(page, size));

        var items = examsPage.getContent().stream()
            .map(exam -> {
                String examType = exam.getExamType() != null ? exam.getExamType() : "CUSTOM";
                StudySection section = StudySection.resolve(examType);
                return new ExamListResponse.ExamSummaryDto(
                    exam.getExamId().toString(),
                    exam.getName(),
                    examType,
                    exam.getYear(),
                    countQuestionsForList(exam),
                    "MEDIUM",
                    exam.getDuration() != null ? exam.getDuration() : 0,
                    coinCost,
                    exam.isHasLanguageSelection(),
                    section != null ? section.id() : ""
                );
            })
            .toList();

        return new ExamListResponse(items, page, size, examsPage.getTotalElements(), userSectionId);
    }

    /**
     * Total de questões exibido no card. Em provas com seleção de língua o aluno faz
     * apenas uma língua estrangeira, então conta-se: neutras (pt_br) + a maior das duas
     * línguas (inglês/espanhol têm a mesma quantidade no ENEM/FUVEST) — não as duas somadas.
     */
    private int countQuestionsForList(Exam exam) {
        UUID examId = exam.getExamId();
        if (!exam.isHasLanguageSelection()) {
            return (int) questionRepository.countByExamId(examId);
        }
        long en = 0, es = 0, neutral = 0;
        for (var q : questionRepository.findByExamIdOrdered(examId)) {
            String f = QuestionLanguageUtil.foreignLanguageOf(q);
            if ("en".equals(f)) en++;
            else if ("es".equals(f)) es++;
            else neutral++;
        }
        return (int) (neutral + Math.max(en, es));
    }
}
