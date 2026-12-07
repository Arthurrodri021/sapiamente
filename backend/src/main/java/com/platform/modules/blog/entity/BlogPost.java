package com.platform.modules.blog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Artigo do blog público. {@code status} e {@code category} são enum-as-VARCHAR validados na
 * aplicação. Visível ao público = status PUBLISHED/SCHEDULED com {@code publishedAt <= agora}.
 */
@Entity
@Table(name = "blog_posts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BlogPost {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_SCHEDULED = "SCHEDULED";
    public static final Set<String> STATUSES = Set.of(STATUS_DRAFT, STATUS_PUBLISHED, STATUS_SCHEDULED);
    /** Status que podem aparecer ao público (desde que {@code publishedAt <= agora}). */
    public static final Set<String> VISIBLE_STATUSES = Set.of(STATUS_PUBLISHED, STATUS_SCHEDULED);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "post_id")
    private UUID id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private String title;

    @Column
    private String excerpt;

    @Column(nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String content = "";

    @Column(name = "cover_url")
    private String coverUrl;

    @Column(nullable = false)
    private String category;

    /** CSV de tags. */
    @Column
    private String tags;

    @Column(name = "author_name")
    private String authorName;

    @Column(nullable = false)
    @Builder.Default
    private String status = STATUS_DRAFT;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "reading_minutes", nullable = false)
    @Builder.Default
    private int readingMinutes = 1;

    @Column(name = "seo_title")
    private String seoTitle;

    @Column(name = "seo_description")
    private String seoDescription;

    /** Título + resumo normalizados (minúsculas, sem acento) — mantido pela aplicação. */
    @Column(name = "search_text", nullable = false)
    @Builder.Default
    private String searchText = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    /** Visível ao público no instante {@code now}? */
    public boolean isVisibleAt(Instant now) {
        return VISIBLE_STATUSES.contains(status) && publishedAt != null && !publishedAt.isAfter(now);
    }
}
