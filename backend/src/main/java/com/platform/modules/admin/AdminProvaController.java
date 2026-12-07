package com.platform.modules.admin;

import com.platform.modules.admin.dto.AddImagesResponse;
import com.platform.modules.admin.dto.ProvaDetailResponse;
import com.platform.modules.admin.dto.ProvaListItemResponse;
import com.platform.modules.admin.dto.ProvaUploadResponse;
import com.platform.modules.admin.dto.UpdateProvaMetadataRequest;
import com.platform.modules.admin.dto.UpdateProvaStatusRequest;
import com.platform.modules.admin.dto.UpdateQuestionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Gestão de provas pelo admin (handoff-admin.md §3.3 / §5).
 * Todas as rotas exigem a role ADMIN (também reforçado no SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin/provas")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Provas", description = "Upload e publicação de provas (somente ADMIN)")
public class AdminProvaController {

    private final AdminProvaService provaService;

    @PostMapping(consumes = "multipart/form-data")
    @Operation(summary = "Enviar prova (JSON ou PDF) + imagens + gabarito", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ProvaUploadResponse> upload(
        @RequestPart("file") MultipartFile file,
        @RequestPart(value = "images", required = false) List<MultipartFile> images,
        @RequestPart(value = "gabarito", required = false) MultipartFile gabarito,
        @RequestParam(value = "replace", required = false, defaultValue = "false") boolean replace,
        @RequestParam(value = "jobId", required = false) String jobId,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        String uploadedBy = userDetails != null ? userDetails.getUsername() : null;
        return ResponseEntity.ok(provaService.upload(file, images, gabarito, replace, uploadedBy, jobId));
    }

    @PostMapping(value = "/{provaId}/images", consumes = "multipart/form-data")
    @Operation(summary = "Enviar imagens avulsas para a prova (R2)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AddImagesResponse> addImages(
        @PathVariable UUID provaId,
        @RequestPart("images") List<MultipartFile> images,
        @RequestParam(value = "jobId", required = false) String jobId
    ) {
        return ResponseEntity.ok(provaService.addImages(provaId, images, jobId));
    }

    @GetMapping("/progress/{jobId}")
    @Operation(summary = "Progresso REAL de uma importação em andamento", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<com.platform.modules.admin.dto.ImportProgressResponse> progress(@PathVariable String jobId) {
        return ResponseEntity.ok(provaService.getProgress(jobId));
    }

    @GetMapping
    @Operation(summary = "Listar uploads de prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ProvaListItemResponse>> list(
        @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(provaService.list(status));
    }

    @GetMapping("/exams")
    @Operation(summary = "Listar TODAS as provas do sistema (para edição)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<com.platform.modules.admin.dto.ExamListItemResponse>> listExams(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(provaService.listExams(q, status));
    }

    @PatchMapping("/{provaId}/status")
    @Operation(summary = "Publicar / rascunho / agendar prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> updateStatus(
        @PathVariable UUID provaId,
        @Valid @RequestBody UpdateProvaStatusRequest request
    ) {
        provaService.updateStatus(provaId, request.status());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{provaId}")
    @Operation(summary = "Detalhe da prova para revisão (com gabarito)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ProvaDetailResponse> detail(@PathVariable UUID provaId) {
        return ResponseEntity.ok(provaService.getDetail(provaId));
    }

    @GetMapping("/{provaId}/export")
    @Operation(summary = "Exportar a prova como JSON (schema de importação)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<com.platform.modules.admin.dto.ImportExamRequest> export(@PathVariable UUID provaId) {
        com.platform.modules.admin.dto.ImportExamRequest json = provaService.exportExam(provaId);
        String fileName = (json.exam() != null && json.exam().examCode() != null ? json.exam().examCode() : "prova") + ".json";
        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
            .body(json);
    }

    @PutMapping("/{provaId}/questions/{questionId}")
    @Operation(summary = "Editar questão da prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ProvaDetailResponse.Question> updateQuestion(
        @PathVariable UUID provaId,
        @PathVariable UUID questionId,
        @Valid @RequestBody UpdateQuestionRequest request
    ) {
        return ResponseEntity.ok(provaService.updateQuestion(provaId, questionId, request));
    }

    @PostMapping("/{provaId}/questions")
    @Operation(summary = "Adicionar questão em branco à prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ProvaDetailResponse.Question> addQuestion(@PathVariable UUID provaId) {
        return ResponseEntity.ok(provaService.addQuestion(provaId));
    }

    @DeleteMapping("/{provaId}/questions/{questionId}")
    @Operation(summary = "Remover questão da prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> deleteQuestion(
        @PathVariable UUID provaId,
        @PathVariable UUID questionId
    ) {
        provaService.deleteQuestion(provaId, questionId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{provaId}")
    @Operation(summary = "Editar metadados da prova", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> updateMetadata(
        @PathVariable UUID provaId,
        @Valid @RequestBody UpdateProvaMetadataRequest request
    ) {
        provaService.updateMetadata(provaId, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{provaId}")
    @Operation(summary = "Excluir prova inteira", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> deleteProva(@PathVariable UUID provaId) {
        provaService.deleteProva(provaId);
        return ResponseEntity.noContent().build();
    }
}
