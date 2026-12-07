package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminTriDtos;
import com.platform.modules.admin.dto.AdminTriDtos.EquatingImportResponse;
import com.platform.modules.admin.dto.AdminTriDtos.TriImportResponse;
import com.platform.modules.exams.entity.ExamAreaEquating;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.ExamAreaEquatingRepository;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminTriServiceTest {

    @Mock QuestionRepository questionRepository;
    @Mock QuestionTriParamRepository triParamRepository;
    @Mock ExamRepository examRepository;
    @Mock ExamAreaEquatingRepository equatingRepository;
    @Mock QuestionDifficultyService difficultyService;
    @InjectMocks AdminTriService service;

    private Question q(String code) {
        Question question = new Question();
        question.setQuestionId(UUID.randomUUID());
        question.setQuestionCode(code);
        return question;
    }

    /** Questão do novo fluxo: questionCode legível preservado + CO_ITEM no campo co_item. */
    private Question qWithCoItem(String questionCode, String coItem) {
        Question question = q(questionCode);
        question.setCoItem(coItem);
        return question;
    }

    @Test
    void import_classifiesCalibratedAnnulledInvalid_andReportsUnmatched() {
        String csv = """
            CO_ITEM;TX_GABARITO;SG_AREA;NU_PARAM_A;NU_PARAM_B;NU_PARAM_C;IN_ITEM_ABAN
            ABC123;A;CN;1,2;0,5;0,18;0
            DEF456;B;CH;;;;1
            GHI789;C;MT;-1,0;0;0,2;0
            ZZZ999;D;LC;1,0;0;0,2;0
            """;
        MockMultipartFile file = new MockMultipartFile("file", "ITENS.csv", "text/csv",
            csv.getBytes(StandardCharsets.UTF_8));

        // ZZZ999 não casa com nenhuma questão.
        when(questionRepository.findByQuestionCodeIn(any()))
            .thenReturn(List.of(q("ABC123"), q("DEF456"), q("GHI789")));
        when(questionRepository.findByCoItemIn(any())).thenReturn(List.of());
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of());

        TriImportResponse res = service.importMicrodata(file, 1.0, "ENEM 2023");

        assertThat(res.totalRows()).isEqualTo(4);
        assertThat(res.matched()).isEqualTo(3);
        assertThat(res.unmatched()).isEqualTo(1);
        assertThat(res.calibrated()).isEqualTo(1); // ABC123
        assertThat(res.annulled()).isEqualTo(1);   // DEF456
        assertThat(res.invalid()).isEqualTo(1);    // GHI789 (a<=0)
        assertThat(res.sampleUnmatched()).contains("ZZZ999");
        verify(triParamRepository, times(3)).save(any(QuestionTriParam.class));
    }

    @Test
    void import_matchesByCoItem_preservingReadableQuestionCode() {
        // Novo fluxo: a questão guarda o questionCode legível e o CO_ITEM em co_item. O import casa
        // pelo co_item (findByQuestionCodeIn não acha, pois question_code != CO_ITEM).
        String csv = """
            CO_ITEM;TX_GABARITO;SG_AREA;NU_PARAM_A;NU_PARAM_B;NU_PARAM_C;IN_ITEM_ABAN
            ABC123;A;CN;1,2;0,5;0,18;0
            """;
        MockMultipartFile file = new MockMultipartFile("file", "ITENS.csv", "text/csv",
            csv.getBytes(StandardCharsets.UTF_8));
        when(questionRepository.findByQuestionCodeIn(any())).thenReturn(List.of());
        when(questionRepository.findByCoItemIn(any()))
            .thenReturn(List.of(qWithCoItem("ENEM_2025_PPL_D2_91", "ABC123")));
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of());

        TriImportResponse res = service.importMicrodata(file, 1.0, "ENEM 2025");

        assertThat(res.matched()).isEqualTo(1);
        assertThat(res.unmatched()).isEqualTo(0);
        assertThat(res.calibrated()).isEqualTo(1);
        verify(triParamRepository, times(1)).save(any(QuestionTriParam.class));
    }

    @Test
    void import_deduplicatesRepeatedCoItemAcrossCadernos() {
        // O mesmo CO_ITEM aparece em vários cadernos (CO_PROVA) do CSV → grava o param UMA vez,
        // sem violar a unicidade de question_tri_params.question_id.
        String csv = """
            CO_ITEM;TX_GABARITO;SG_AREA;NU_PARAM_A;NU_PARAM_B;NU_PARAM_C;IN_ITEM_ABAN
            ABC123;A;CN;1,2;0,5;0,18;0
            ABC123;A;CN;1,2;0,5;0,18;0
            ABC123;A;CN;1,2;0,5;0,18;0
            """;
        MockMultipartFile file = new MockMultipartFile("file", "ITENS.csv", "text/csv",
            csv.getBytes(StandardCharsets.UTF_8));
        when(questionRepository.findByQuestionCodeIn(any())).thenReturn(List.of(q("ABC123")));
        when(questionRepository.findByCoItemIn(any())).thenReturn(List.of());
        when(triParamRepository.findByQuestionIdIn(any())).thenReturn(List.of());

        TriImportResponse res = service.importMicrodata(file, 1.0, "ENEM 2023");

        assertThat(res.totalRows()).isEqualTo(3);
        assertThat(res.matched()).isEqualTo(1);      // 1 item distinto (não 3)
        assertThat(res.calibrated()).isEqualTo(1);
        verify(triParamRepository, times(1)).save(any(QuestionTriParam.class)); // UMA vez, não 3
    }

    @Test
    void import_emptyFile_throws() {
        MockMultipartFile empty = new MockMultipartFile("file", "x.csv", "text/csv", new byte[0]);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.importMicrodata(empty, 1.0, null))
            .isInstanceOf(com.platform.shared.exception.BusinessException.class);
    }

    @Test
    void importEquating_upsertsValidAreas_andWarnsUnknown() {
        UUID examId = UUID.randomUUID();
        String csv = """
            area;slope;intercept;r;rmse;n
            CN;0,9126;47,17;0,990;10,5;8000
            MT;1.4272;-188.12;0.992;16.1;8000
            XX;1.0;0.0;;;
            """;
        MockMultipartFile file = new MockMultipartFile("file", "ENEM 2025 AMARELO.csv", "text/csv",
            csv.getBytes(StandardCharsets.UTF_8));
        when(examRepository.existsById(examId)).thenReturn(true);
        when(equatingRepository.findByExamId(examId)).thenReturn(List.of());

        EquatingImportResponse res = service.importEquating(examId.toString(), file);

        assertThat(res.imported()).isEqualTo(2);          // CN e MT (XX ignorada)
        assertThat(res.warnings()).anyMatch(w -> w.contains("XX"));
        assertThat(res.areas()).extracting(AdminTriDtos.EquatingRow::area).containsExactly("CN", "MT");
        assertThat(res.areas().get(0).slope()).isEqualTo(0.9126);
        assertThat(res.areas().get(1).intercept()).isEqualTo(-188.12);
        verify(equatingRepository, times(2)).save(any(ExamAreaEquating.class));
    }

    @Test
    void importEquating_unknownExam_throws() {
        UUID examId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "eq.csv", "text/csv",
            "area;slope;intercept\nCN;1;0\n".getBytes(StandardCharsets.UTF_8));
        when(examRepository.existsById(examId)).thenReturn(false);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> service.importEquating(examId.toString(), file))
            .isInstanceOf(com.platform.shared.exception.BusinessException.class);
    }
}
