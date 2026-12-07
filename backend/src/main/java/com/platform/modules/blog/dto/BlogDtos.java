package com.platform.modules.blog.dto;

import java.util.List;

/** Contratos públicos do blog (sem login). */
public final class BlogDtos {

    private BlogDtos() {}

    /** Card da listagem — sem {@code content}. */
    public record BlogPostSummary(
        String slug,
        String title,
        String excerpt,
        String coverUrl,
        String category,
        String categoryLabel,
        List<String> tags,
        String authorName,
        String publishedAt,
        int readingMinutes
    ) {}

    /** Artigo completo. */
    public record BlogPostDetail(
        String slug,
        String title,
        String excerpt,
        String content,
        String coverUrl,
        String category,
        String categoryLabel,
        List<String> tags,
        String authorName,
        String publishedAt,
        String updatedAt,
        int readingMinutes,
        String seoTitle,
        String seoDescription
    ) {}

    public record BlogPostPage(
        List<BlogPostSummary> items,
        int page,
        int size,
        long totalItems,
        int totalPages
    ) {}
}
