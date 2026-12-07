package com.platform.modules.exams;

import com.platform.modules.exams.dto.ExamListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
@Tag(name = "Exams", description = "Listagem de simulados disponíveis")
public class ExamController {

    private final ExamService examService;

    @GetMapping
    @Operation(summary = "Listar simulados", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ExamListResponse> listExams(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @AuthenticationPrincipal UserDetails user
    ) {
        // Teto 200: as provas são poucas (dezenas) e a lista é filtrada no cliente por Prova/Ano/Tipo.
        return ResponseEntity.ok(examService.listExams(page, Math.min(size, 200),
            user != null ? user.getUsername() : null));
    }
}
