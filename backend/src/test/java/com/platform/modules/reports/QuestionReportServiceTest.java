package com.platform.modules.reports;

import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.reports.dto.ReportQuestionRequest;
import com.platform.modules.reports.entity.QuestionReport;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuestionReportServiceTest {

    @Mock QuestionReportRepository reportRepository;
    @Mock QuestionRepository questionRepository;
    @Mock UserRepository userRepository;
    @InjectMocks QuestionReportService service;

    private final UUID questionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final String email = "ana@x.com";

    private void stubQuestionAndUser() {
        when(questionRepository.existsById(questionId)).thenReturn(true);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(User.builder().id(userId).email(email).build()));
    }

    @Test
    void report_newQuestion_savesOpenReport() {
        stubQuestionAndUser();
        when(reportRepository.findByQuestionIdAndUserId(questionId, userId)).thenReturn(Optional.empty());

        service.report(questionId.toString(), email, new ReportQuestionRequest("GABARITO", "errado"));

        ArgumentCaptor<QuestionReport> captor = ArgumentCaptor.forClass(QuestionReport.class);
        verify(reportRepository).save(captor.capture());
        QuestionReport saved = captor.getValue();
        assertThat(saved.getQuestionId()).isEqualTo(questionId);
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getReason()).isEqualTo("GABARITO");
        assertThat(saved.getComment()).isEqualTo("errado");
        assertThat(saved.getStatus()).isEqualTo(QuestionReport.STATUS_OPEN);
    }

    @Test
    void report_existingReport_reopensAndUpdates() {
        stubQuestionAndUser();
        QuestionReport existing = QuestionReport.builder()
            .questionId(questionId).userId(userId).reason("IMAGEM")
            .status(QuestionReport.STATUS_RESOLVED).build();
        when(reportRepository.findByQuestionIdAndUserId(questionId, userId)).thenReturn(Optional.of(existing));

        service.report(questionId.toString(), email, new ReportQuestionRequest("ENUNCIADO", null));

        assertThat(existing.getReason()).isEqualTo("ENUNCIADO");
        assertThat(existing.getComment()).isNull();
        assertThat(existing.getStatus()).isEqualTo(QuestionReport.STATUS_OPEN);
        assertThat(existing.getResolvedAt()).isNull();
        verify(reportRepository).save(existing);
    }

    @Test
    void report_unknownReason_normalizesToOutro() {
        stubQuestionAndUser();
        when(reportRepository.findByQuestionIdAndUserId(questionId, userId)).thenReturn(Optional.empty());

        service.report(questionId.toString(), email, new ReportQuestionRequest("qualquer-coisa", null));

        ArgumentCaptor<QuestionReport> captor = ArgumentCaptor.forClass(QuestionReport.class);
        verify(reportRepository).save(captor.capture());
        assertThat(captor.getValue().getReason()).isEqualTo("OUTRO");
    }

    @Test
    void report_unknownQuestion_throwsNotFound() {
        when(questionRepository.existsById(questionId)).thenReturn(false);

        assertThatThrownBy(() -> service.report(questionId.toString(), email,
            new ReportQuestionRequest("GABARITO", null)))
            .isInstanceOf(BusinessException.class);
        verify(reportRepository, never()).save(any());
    }

    @Test
    void report_invalidQuestionId_throwsNotFound() {
        assertThatThrownBy(() -> service.report("nao-e-uuid", email,
            new ReportQuestionRequest("GABARITO", null)))
            .isInstanceOf(BusinessException.class);
        verifyNoInteractions(reportRepository);
    }
}
