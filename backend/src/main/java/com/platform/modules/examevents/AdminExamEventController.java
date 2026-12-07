package com.platform.modules.examevents;

import com.platform.modules.examevents.dto.ExamEventDtos.AdminExamEvent;
import com.platform.modules.examevents.dto.ExamEventDtos.AdminExamEventRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Cadastro das datas de prova (popup de contagem regressiva e lembretes). Somente ADMIN. */
@RestController
@RequestMapping("/api/admin/exam-events")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Datas de prova", description = "Cadastro das datas das provas (somente ADMIN)")
@SecurityRequirement(name = "bearerAuth")
public class AdminExamEventController {

    private final ExamEventService examEventService;

    @GetMapping
    @Operation(summary = "Listar todas as provas cadastradas")
    public ResponseEntity<List<AdminExamEvent>> list() {
        return ResponseEntity.ok(examEventService.listAll());
    }

    @PostMapping
    @Operation(summary = "Cadastrar prova")
    public ResponseEntity<AdminExamEvent> create(@Valid @RequestBody AdminExamEventRequest request) {
        return ResponseEntity.ok(examEventService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar prova")
    public ResponseEntity<AdminExamEvent> update(@PathVariable UUID id, @Valid @RequestBody AdminExamEventRequest request) {
        return ResponseEntity.ok(examEventService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Excluir prova (remove também as escolhas dos alunos)")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        examEventService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
