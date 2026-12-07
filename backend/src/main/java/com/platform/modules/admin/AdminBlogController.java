package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminBlogDtos.AdminBlogPostResponse;
import com.platform.modules.admin.dto.AdminBlogDtos.BlogPostRequest;
import com.platform.modules.admin.dto.AdminBlogDtos.CoverUploadResponse;
import com.platform.modules.admin.dto.AdminBlogDtos.SchedulePostRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Administração do blog — somente ADMIN. */
@RestController
@RequestMapping("/api/admin/blog")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Blog", description = "Artigos do blog: CRUD, publicar/despublicar/agendar e capa (somente ADMIN)")
public class AdminBlogController {

    private final AdminBlogService blogService;

    @GetMapping("/posts")
    @Operation(summary = "Listar artigos (todos os status)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<AdminBlogPostResponse>> list() {
        return ResponseEntity.ok(blogService.list());
    }

    @GetMapping("/posts/{id}")
    @Operation(summary = "Detalhe do artigo", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(blogService.get(id));
    }

    @PostMapping("/posts")
    @Operation(summary = "Criar artigo", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> create(@Valid @RequestBody BlogPostRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(blogService.create(req));
    }

    @PutMapping("/posts/{id}")
    @Operation(summary = "Editar artigo", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> update(@PathVariable UUID id,
                                                        @Valid @RequestBody BlogPostRequest req) {
        return ResponseEntity.ok(blogService.update(id, req));
    }

    @DeleteMapping("/posts/{id}")
    @Operation(summary = "Excluir artigo (e a capa no R2)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        blogService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/posts/{id}/publish")
    @Operation(summary = "Publicar agora", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(blogService.publish(id));
    }

    @PostMapping("/posts/{id}/unpublish")
    @Operation(summary = "Despublicar (volta a rascunho)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> unpublish(@PathVariable UUID id) {
        return ResponseEntity.ok(blogService.unpublish(id));
    }

    @PostMapping("/posts/{id}/schedule")
    @Operation(summary = "Agendar publicação", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<AdminBlogPostResponse> schedule(@PathVariable UUID id,
                                                          @Valid @RequestBody SchedulePostRequest req) {
        return ResponseEntity.ok(blogService.schedule(id, req.publishedAt()));
    }

    @PostMapping(value = "/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Enviar capa (JPEG/PNG/WebP, máx. 5 MB) para o R2",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<CoverUploadResponse> uploadCover(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(blogService.uploadCover(file));
    }
}
