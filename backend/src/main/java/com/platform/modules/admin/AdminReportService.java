package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminReportDtos.*;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Moderação de questões reportadas (somente ADMIN). Agrega as denúncias OPEN por questão e
 * resolve a fila: "revisar" dispensa as denúncias (mantém a questão); "remover" exclui a
 * questão e seus dependentes (opções, respostas de simulado/roleta, denúncias em cascata).
 * Toda resolução grava um registro de auditoria em {@code question_report_resolutions} (histórico).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminReportService {

    /** Rótulos legíveis dos códigos de motivo (espelha o picker do aluno no frontend). */
    private static final Map<String, String> REASON_LABELS = Map.of(
        "GABARITO", "Gabarito incorreto",
        "ENUNCIADO", "Enunciado incompleto",
        "IMAGEM", "Imagem não carrega",
        "ALTERNATIVAS", "Alternativas erradas",
        "OUTRO", "Outro"
    );

    private final QuestionReportRepository reportRepository;
    private final QuestionReportResolutionRepository resolutionRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final RoletaSessionAnswerRepository roletaSessionAnswerRepository;
    private final UserRepository userRepository;

    /** Fila de moderação: questões com denúncias abertas, mais reportadas primeiro. */
    @Transactional(readOnly = true)
    public List<ReportedQuestionResponse> list() {
        List<QuestionReport> open = reportRepository.findByStatusOrderByCreatedAtDesc(QuestionReport.STATUS_OPEN);

        // Agrupa por questão preservando ordem de inserção (a 1ª vista é a mais recente).
        Map<UUID, List<QuestionReport>> byQuestion = open.stream()
            .collect(Collectors.groupingBy(QuestionReport::getQuestionId, LinkedHashMap::new, Collectors.toList()));

        Map<UUID, Question> questions = questionRepository.findAllById(byQuestion.keySet()).stream()
            .collect(Collectors.toMap(Question::getQuestionId, q -> q));

        return byQuestion.entrySet().stream()
            .map(e -> {
                Question q = questions.get(e.getKey());
                String statement = q != null && q.getStatement() != null ? q.getStatement() : "(questão sem enunciado)";
                String subject = q != null && q.getSubject() != null ? q.getSubject() : "—";
                return new ReportedQuestionResponse(
                    e.getKey().toString(),
                    e.getValue().size(),
                    statement,
                    subject,
                    topReasonLabel(e.getValue())
                );
            })
            .sorted(Comparator.comparingInt(ReportedQuestionResponse::reports).reversed())
            .toList();
    }

    /** Detalhe de uma questão reportada: denúncias individuais + quebra por motivo + a questão (preview/edição). */
    @Transactional(readOnly = true)
    public ReportedQuestionDetailResponse detail(String questionId) {
        UUID questionUuid = parseQuestionId(questionId);

        Question question = questionRepository.findWithOptionsById(questionUuid)
            .orElseThrow(() -> BusinessException.notFound("Questão"));

        List<QuestionReport> open = reportRepository
            .findByQuestionIdAndStatusOrderByCreatedAtDesc(questionUuid, QuestionReport.STATUS_OPEN);

        // Nomes dos alunos que reportaram (resolução em lote para evitar N+1).
        Set<UUID> userIds = open.stream().map(QuestionReport::getUserId).collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(userIds).stream()
            .collect(Collectors.toMap(User::getId, u -> u.getName() != null ? u.getName() : "Aluno"));

        List<ReportEntry> reports = open.stream()
            .map(r -> new ReportEntry(
                names.getOrDefault(r.getUserId(), "Aluno"),
                r.getReason(),
                reasonLabel(r.getReason()),
                r.getComment(),
                r.getCreatedAt()))
            .toList();

        // Quebra por motivo (decrescente), preservando rótulos legíveis.
        List<ReasonCount> breakdown = open.stream()
            .collect(Collectors.groupingBy(QuestionReport::getReason, LinkedHashMap::new, Collectors.counting()))
            .entrySet().stream()
            .map(e -> new ReasonCount(e.getKey(), reasonLabel(e.getKey()), e.getValue()))
            .sorted(Comparator.comparingLong(ReasonCount::count).reversed())
            .toList();

        List<OptionView> options = question.getOptions().stream()
            .sorted(Comparator.comparingInt(QuestionOption::getPosition))
            .map(o -> new OptionView(o.getLabel(), o.getStatement(), o.isCorrect(), o.getComment()))
            .toList();

        return new ReportedQuestionDetailResponse(
            question.getQuestionId().toString(),
            question.getExamId() != null ? question.getExamId().toString() : null,
            question.getStatement() != null ? question.getStatement() : "",
            question.getSubject() != null ? question.getSubject() : "—",
            question.getLanguage(),
            question.getQuestionType(),
            open.size(),
            breakdown,
            reports,
            options
        );
    }

    /** Histórico de moderação: denúncias já resolvidas (revisadas ou removidas), mais recentes primeiro. */
    @Transactional(readOnly = true)
    public List<ResolvedReportResponse> history() {
        return resolutionRepository.findTop200ByOrderByResolvedAtDesc().stream()
            .map(r -> new ResolvedReportResponse(
                r.getQuestionId().toString(),
                r.getStatement() != null ? r.getStatement() : "(questão sem enunciado)",
                r.getSubject() != null ? r.getSubject() : "—",
                r.getReportsCount(),
                reasonLabel(r.getTopReason()),
                r.getAction(),
                r.getResolvedBy(),
                r.getResolvedAt()))
            .toList();
    }

    /** Resolve a questão reportada conforme a ação ("revisar" dispensa, "remover" exclui). */
    @Transactional
    public void resolve(String questionId, String action, String adminEmail) {
        UUID questionUuid = parseQuestionId(questionId);

        // Snapshot ANTES de agir (a remoção apaga a questão e as denúncias em cascata).
        List<QuestionReport> open = reportRepository
            .findByQuestionIdAndStatusOrderByCreatedAtDesc(questionUuid, QuestionReport.STATUS_OPEN);
        Question question = questionRepository.findById(questionUuid).orElse(null);
        String statement = question != null && question.getStatement() != null ? question.getStatement() : null;
        String subject = question != null ? question.getSubject() : null;
        String topReasonCode = topReasonCode(open);

        if ("remover".equals(action)) {
            removeQuestion(questionUuid, question);
            recordResolution(questionUuid, statement, subject, open.size(), topReasonCode,
                QuestionReportResolution.ACTION_REMOVIDO, adminEmail);
        } else {
            int resolved = reportRepository.resolveOpenByQuestionId(questionUuid, Instant.now());
            recordResolution(questionUuid, statement, subject, resolved, topReasonCode,
                QuestionReportResolution.ACTION_REVISADO, adminEmail);
            log.info("event=report_dismissed questionId={} resolvedReports={} by={}", questionUuid, resolved, adminEmail);
        }
    }

    /** Exclui a questão e tudo que a referencia (FKs RESTRICT exigem limpar respostas antes). */
    private void removeQuestion(UUID questionUuid, Question question) {
        if (question == null) {
            throw BusinessException.notFound("Questão");
        }
        attemptAnswerRepository.deleteByQuestionId(questionUuid);
        roletaSessionAnswerRepository.deleteByQuestionId(questionUuid);
        questionOptionRepository.deleteByQuestionId(questionUuid);
        // question_reports tem ON DELETE CASCADE → some junto com a questão.
        questionRepository.delete(question);

        log.info("event=reported_question_removed questionId={}", questionUuid);
    }

    /** Grava o registro de auditoria da resolução (histórico de moderação). */
    private void recordResolution(UUID questionId, String statement, String subject, int reports,
                                  String topReasonCode, String action, String adminEmail) {
        resolutionRepository.save(QuestionReportResolution.builder()
            .questionId(questionId)
            .statement(statement)
            .subject(subject)
            .reportsCount(reports)
            .topReason(topReasonCode)
            .action(action)
            .resolvedBy(adminEmail)
            .resolvedAt(Instant.now())
            .build());
    }

    private UUID parseQuestionId(String questionId) {
        try {
            return UUID.fromString(questionId);
        } catch (IllegalArgumentException e) {
            throw BusinessException.notFound("Questão");
        }
    }

    /** Código do motivo mais frequente entre as denúncias abertas da questão (null se vazio). */
    private String topReasonCode(List<QuestionReport> reports) {
        return reports.stream()
            .collect(Collectors.groupingBy(QuestionReport::getReason, Collectors.counting()))
            .entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse(null);
    }

    /** Rótulo do motivo mais frequente entre as denúncias abertas da questão. */
    private String topReasonLabel(List<QuestionReport> reports) {
        return reasonLabel(topReasonCode(reports));
    }

    private String reasonLabel(String code) {
        if (code == null) return "Outro";
        return REASON_LABELS.getOrDefault(code, "Outro");
    }
}
