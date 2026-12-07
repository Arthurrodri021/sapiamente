package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminReportDtos.ReportedQuestionDetailResponse;
import com.platform.modules.admin.dto.AdminReportDtos.ReportedQuestionResponse;
import com.platform.modules.admin.dto.AdminReportDtos.ResolvedReportResponse;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.AttemptAnswerRepository;
import com.platform.modules.exams.repository.QuestionOptionRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.reports.QuestionReportRepository;
import com.platform.modules.reports.QuestionReportResolutionRepository;
import com.platform.modules.reports.entity.QuestionReport;
import com.platform.modules.reports.entity.QuestionReportResolution;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminReportServiceTest {

    @Mock QuestionReportRepository reportRepository;
    @Mock QuestionReportResolutionRepository resolutionRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock RoletaSessionAnswerRepository roletaSessionAnswerRepository;
    @Mock UserRepository userRepository;
    @InjectMocks AdminReportService service;

    private final UUID qA = UUID.randomUUID();
    private final UUID qB = UUID.randomUUID();

    private QuestionReport report(UUID questionId, String reason) {
        return QuestionReport.builder().questionId(questionId).reason(reason)
            .status(QuestionReport.STATUS_OPEN).build();
    }

    private QuestionReport report(UUID questionId, UUID userId, String reason, String comment) {
        return QuestionReport.builder().questionId(questionId).userId(userId).reason(reason)
            .comment(comment).status(QuestionReport.STATUS_OPEN).createdAt(Instant.now()).build();
    }

    private Question question(UUID id, String statement, String subject) {
        Question q = new Question();
        q.setQuestionId(id);
        q.setStatement(statement);
        q.setSubject(subject);
        return q;
    }

    private QuestionOption option(String label, String text, boolean correct, int position) {
        QuestionOption o = new QuestionOption();
        o.setAnswerId(UUID.randomUUID());
        o.setLabel(label);
        o.setStatement(text);
        o.setCorrect(correct);
        o.setPosition(position);
        return o;
    }

    @Test
    void list_aggregatesByQuestion_topReason_sortedByCount() {
        // qA: 1 report (GABARITO); qB: 2 reports (IMAGEM, IMAGEM) → qB primeiro.
        when(reportRepository.findByStatusOrderByCreatedAtDesc(QuestionReport.STATUS_OPEN))
            .thenReturn(List.of(report(qA, "GABARITO"), report(qB, "IMAGEM"), report(qB, "IMAGEM")));
        when(questionRepository.findAllById(any())).thenReturn(List.of(
            question(qA, "Enunciado A", "Matemática"),
            question(qB, "Enunciado B", "Física")));

        List<ReportedQuestionResponse> result = service.list();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).questionId()).isEqualTo(qB.toString());
        assertThat(result.get(0).reports()).isEqualTo(2);
        assertThat(result.get(0).topReason()).isEqualTo("Imagem não carrega");
        assertThat(result.get(0).subject()).isEqualTo("Física");
        assertThat(result.get(1).questionId()).isEqualTo(qA.toString());
        assertThat(result.get(1).reports()).isEqualTo(1);
        assertThat(result.get(1).topReason()).isEqualTo("Gabarito incorreto");
    }

    @Test
    void detail_returnsBreakdownReportsAndOptions() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        Question q = question(qA, "Enunciado A", "Matemática");
        q.setLanguage("pt_br");
        q.setQuestionType("single");
        q.setExamId(qB);
        q.setOptions(List.of(option("B", "texto B", true, 1), option("A", "texto A", false, 0)));

        when(questionRepository.findWithOptionsById(qA)).thenReturn(Optional.of(q));
        when(reportRepository.findByQuestionIdAndStatusOrderByCreatedAtDesc(qA, QuestionReport.STATUS_OPEN))
            .thenReturn(List.of(
                report(qA, u1, "GABARITO", "a resposta certa é a B"),
                report(qA, u2, "GABARITO", null),
                report(qA, u1, "IMAGEM", "imagem quebrada")));
        when(userRepository.findAllById(any())).thenReturn(List.of(
            User.builder().id(u1).name("Ana").build(),
            User.builder().id(u2).name("Bruno").build()));

        ReportedQuestionDetailResponse d = service.detail(qA.toString());

        assertThat(d.examId()).isEqualTo(qB.toString());
        assertThat(d.totalReports()).isEqualTo(3);
        // Quebra por motivo decrescente: GABARITO (2) antes de IMAGEM (1).
        assertThat(d.reasonBreakdown()).hasSize(2);
        assertThat(d.reasonBreakdown().get(0).reason()).isEqualTo("GABARITO");
        assertThat(d.reasonBreakdown().get(0).count()).isEqualTo(2);
        assertThat(d.reasonBreakdown().get(0).label()).isEqualTo("Gabarito incorreto");
        // Denúncias individuais com nome do aluno e comentário.
        assertThat(d.reports()).hasSize(3);
        assertThat(d.reports().get(0).reporter()).isIn("Ana", "Bruno");
        // Opções ordenadas por position (A antes de B) com gabarito.
        assertThat(d.options()).hasSize(2);
        assertThat(d.options().get(0).label()).isEqualTo("A");
        assertThat(d.options().get(1).label()).isEqualTo("B");
        assertThat(d.options().get(1).correct()).isTrue();
    }

    @Test
    void detail_unknownQuestion_throwsNotFound() {
        when(questionRepository.findWithOptionsById(qA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(qA.toString()))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void resolve_revisar_marksReportsResolved_keepsQuestion_andRecordsHistory() {
        service.resolve(qA.toString(), "revisar", "admin@x.com");

        verify(reportRepository).resolveOpenByQuestionId(eq(qA), any());
        verify(questionRepository, never()).delete(any());

        ArgumentCaptor<QuestionReportResolution> captor = ArgumentCaptor.forClass(QuestionReportResolution.class);
        verify(resolutionRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo(QuestionReportResolution.ACTION_REVISADO);
        assertThat(captor.getValue().getResolvedBy()).isEqualTo("admin@x.com");
        assertThat(captor.getValue().getQuestionId()).isEqualTo(qA);
    }

    @Test
    void resolve_remover_deletesQuestionAndDependents_andRecordsHistory() {
        Question q = question(qA, "Enunciado", "Matemática");
        when(questionRepository.findById(qA)).thenReturn(Optional.of(q));

        service.resolve(qA.toString(), "remover", "admin@x.com");

        verify(attemptAnswerRepository).deleteByQuestionId(qA);
        verify(roletaSessionAnswerRepository).deleteByQuestionId(qA);
        verify(questionOptionRepository).deleteByQuestionId(qA);
        verify(questionRepository).delete(q);

        ArgumentCaptor<QuestionReportResolution> captor = ArgumentCaptor.forClass(QuestionReportResolution.class);
        verify(resolutionRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo(QuestionReportResolution.ACTION_REMOVIDO);
        assertThat(captor.getValue().getStatement()).isEqualTo("Enunciado");
    }

    @Test
    void resolve_remover_unknownQuestion_throwsNotFound() {
        when(questionRepository.findById(qA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve(qA.toString(), "remover", "admin@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(questionRepository, never()).delete(any());
        verify(resolutionRepository, never()).save(any());
    }

    @Test
    void resolve_invalidId_throwsNotFound() {
        assertThatThrownBy(() -> service.resolve("nao-e-uuid", "revisar", "admin@x.com"))
            .isInstanceOf(BusinessException.class);
        verifyNoInteractions(reportRepository);
    }

    @Test
    void history_mapsResolutionsWithLabels() {
        QuestionReportResolution r = QuestionReportResolution.builder()
            .questionId(qA).statement("Enunciado").subject("Física").reportsCount(3)
            .topReason("IMAGEM").action(QuestionReportResolution.ACTION_REMOVIDO)
            .resolvedBy("admin@x.com").resolvedAt(Instant.now()).build();
        when(resolutionRepository.findTop200ByOrderByResolvedAtDesc()).thenReturn(List.of(r));

        List<ResolvedReportResponse> result = service.history();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).questionId()).isEqualTo(qA.toString());
        assertThat(result.get(0).reports()).isEqualTo(3);
        assertThat(result.get(0).topReason()).isEqualTo("Imagem não carrega");
        assertThat(result.get(0).action()).isEqualTo("REMOVIDO");
        assertThat(result.get(0).resolvedBy()).isEqualTo("admin@x.com");
    }
}
