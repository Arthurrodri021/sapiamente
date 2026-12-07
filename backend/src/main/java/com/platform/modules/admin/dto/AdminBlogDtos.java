package com.platform.modules.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Contratos do CRUD admin do blog. */
public final class AdminBlogDtos {

    private AdminBlogDtos() {}

    /**
     * Criar/editar post. {@code slug} vazio = gerado a partir do título. {@code readingMinutes}
     * vazio = calculado do conteúdo (≈200 palavras/min). {@code status} PUBLISHED com
     * {@code publishedAt} no futuro vira SCHEDULED.
     */
    public record BlogPostRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 160) String slug,
        @Size(max = 500) String excerpt,
        @Size(max = 200_000) String content,
        @Size(max = 500) String coverUrl,
        @NotBlank String category,
        List<String> tags,
        @Size(max = 120) String authorName,
        String status,
        Instant publishedAt,
        @Max(600) Integer readingMinutes,
        @Size(max = 200) String seoTitle,
        @Size(max = 320) String seoDescription
    ) {}

    public record SchedulePostRequest(@NotNull Instant publishedAt) {}

    public record AdminBlogPostResponse(
        String id,
        String slug,
        String title,
        String excerpt,
        String content,
        String coverUrl,
        String category,
        String categoryLabel,
        List<String> tags,
        String authorName,
        /** Status gravado (DRAFT|PUBLISHED|SCHEDULED). */
        String status,
        /** Status efetivo: SCHEDULED cuja data já passou aparece como PUBLISHED. */
        String effectiveStatus,
        String publishedAt,
        int readingMinutes,
        String seoTitle,
        String seoDescription,
        String createdAt,
        String updatedAt
    ) {}

    public record CoverUploadResponse(String url, String key) {}
}
