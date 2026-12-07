package com.platform.modules.examevents;

import com.platform.modules.examevents.dto.ExamEventDtos.SetMyExamEventsRequest;
import com.platform.modules.examevents.dto.ExamEventDtos.StudentExamEventsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Datas das provas para o aluno: contagem regressiva e escolha de quais vai prestar. */
@RestController
@RequestMapping("/api/exam-events")
@RequiredArgsConstructor
@Tag(name = "Datas de prova", description = "Provas futuras e as escolhidas pelo aluno")
@SecurityRequirement(name = "bearerAuth")
public class ExamEventController {

    private final ExamEventService examEventService;

    @GetMapping
    @Operation(summary = "Provas futuras (ativas) com dias restantes e se o aluno vai prestar")
    public ResponseEntity<StudentExamEventsResponse> list(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(examEventService.listForStudent(user.getUsername()));
    }

    @PostMapping("/popup/dismiss")
    @Operation(summary = "Aluno fechou o popup de datas de prova (não mostra de novo hoje)")
    public ResponseEntity<Void> dismissPopup(@AuthenticationPrincipal UserDetails user) {
        examEventService.dismissPopup(user.getUsername());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/mine")
    @Operation(summary = "Definir as provas que o aluno vai prestar (substitui a lista)")
    public ResponseEntity<StudentExamEventsResponse> setMine(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody SetMyExamEventsRequest request
    ) {
        return ResponseEntity.ok(examEventService.setMine(user.getUsername(), request.ids()));
    }
}
