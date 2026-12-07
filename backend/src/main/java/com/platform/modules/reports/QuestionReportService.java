package com.platform.modules.reports;

import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.reports.dto.ReportQuestionRequest;
import com.platform.modules.reports.entity.QuestionReport;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Denúncia de questões pelo aluno. O lado admin (moderação) vive em AdminReportService. */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionReportService {

    /** Códigos de motivo aceitos; desconhecidos viram OUTRO. */
    private static final Set<String> REASONS = Set.of("GABARITO", "ENUNCIADO", "IMAGEM", "ALTERNATIVAS", "OUTRO");

    private final QuestionReportRepository reportRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;

    /**
     * Registra (ou reabre) a denúncia do aluno para a questão. Idempotente por (questão, aluno):
     * se já existe, atualiza motivo/comentário e volta o status para OPEN.
     */
    @Transactional
    public void report(String questionId, String userEmail, ReportQuestionRequest request) {
        UUID questionUuid;
        try {
            questionUuid = UUID.fromString(questionId);
        } catch (IllegalArgumentException e) {
            throw BusinessException.notFound("Questão");
        }
        if (!questionRepository.existsById(questionUuid)) {
            throw BusinessException.notFound("Questão");
        }
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        String reason = normalizeReason(request.reason());
        String comment = (request.comment() != null && !request.comment().isBlank())
            ? request.comment().trim() : null;

        QuestionReport report = reportRepository
            .findByQuestionIdAndUserId(questionUuid, user.getId())
            .map(existing -> {
                existing.setReason(reason);
                existing.setComment(comment);
                existing.setStatus(QuestionReport.STATUS_OPEN);
                existing.setResolvedAt(null);
                existing.setCreatedAt(Instant.now());
                return existing;
            })
            .orElseGet(() -> QuestionReport.builder()
                .questionId(questionUuid)
                .userId(user.getId())
                .reason(reason)
                .comment(comment)
                .build());

        reportRepository.save(report);
        log.info("event=question_reported questionId={} userId={} reason={}", questionUuid, user.getId(), reason);
    }

    private String normalizeReason(String raw) {
        if (raw == null) return "OUTRO";
        String upper = raw.trim().toUpperCase();
        return REASONS.contains(upper) ? upper : "OUTRO";
    }
}
