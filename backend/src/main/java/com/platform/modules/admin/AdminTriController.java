package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminTriDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Import de parâmetros TRI (microdados do INEP) e resumo do acervo calibrado. Somente ADMIN. */
@RestController
@RequestMapping("/api/admin/tri")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · TRI", description = "Parâmetros TRI por questão: import dos microdados e resumo (somente ADMIN)")
public class AdminTriController {

    private final AdminTriService triService;
    private final QuestionDifficultyService difficultyService;

    @GetMapping("/summary")
    @Operation(summary = "Resumo do acervo calibrado", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<TriSummaryResponse> summary() {
        return ResponseEntity.ok(triService.summary());
    }

    @PostMapping(value = "/import", consumes = "multipart/form-data")
    @Operation(summary = "Importar parâmetros dos microdados (CSV de itens)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<TriImportResponse> importMicrodata(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "dScale", required = false) Double dScale,
        @RequestParam(value = "source", required = false) String source
    ) {
        return ResponseEntity.ok(triService.importMicrodata(file, dScale, source));
    }

    @PostMapping(value = "/equating", consumes = "multipart/form-data")
    @Operation(summary = "Importar coeficientes de equalização por área (CSV gerado offline)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<EquatingImportResponse> importEquating(
        @RequestParam("examId") String examId,
        @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(triService.importEquating(examId, file));
    }

    @PostMapping("/recalculate-difficulty")
    @Operation(summary = "Reclassificar a dificuldade das questões pela TRI (terços por área)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<DifficultyRecalcResponse> recalculateDifficulty() {
        return ResponseEntity.ok(difficultyService.recalculateFromTri());
    }
}
