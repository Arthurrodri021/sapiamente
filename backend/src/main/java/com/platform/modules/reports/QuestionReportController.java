package com.platform.modules.reports;

import com.platform.modules.reports.dto.ReportQuestionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Denúncia de questões pelo aluno (qualquer usuário autenticado). */
@RestController
@RequiredArgsConstructor
@Tag(name = "Questões · Denúncias", description = "Aluno reporta uma questão com problema")
public class QuestionReportController {

    private final QuestionReportService reportService;

    @PostMapping("/api/questions/{questionId}/report")
    @Operation(summary = "Reportar questão", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Map<String, Boolean>> report(
        @PathVariable String questionId,
        @Valid @RequestBody ReportQuestionRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        reportService.report(questionId, userDetails.getUsername(), request);
        return ResponseEntity.ok(Map.of("reported", true));
    }
}
