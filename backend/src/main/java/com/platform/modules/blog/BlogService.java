package com.platform.modules.blog;

import com.platform.config.EmailConfig;
import com.platform.modules.blog.dto.BlogDtos.BlogPostDetail;
import com.platform.modules.blog.dto.BlogDtos.BlogPostPage;
import com.platform.modules.blog.dto.BlogDtos.BlogPostSummary;
import com.platform.modules.blog.entity.BlogPost;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitura pública do blog (sem login): só posts PUBLISHED/SCHEDULED com {@code publishedAt <= agora}.
 * Rascunho, agendado no futuro ou slug inexistente → 404 (não revela que o post existe).
 */
@Service
@RequiredArgsConstructor
public class BlogService {

    public static final int MAX_PAGE_SIZE = 50;
    public static final int DEFAULT_PAGE_SIZE = 12;
    public static final int MAX_RELATED = 6;
    private static final int SITEMAP_LIMIT = 5000;

    private final BlogPostRepository repository;
    private final EmailConfig emailConfig;
    private final Clock clock = Clock.systemUTC();

    @Transactional(readOnly = true)
    public BlogPostPage list(Integer page, Integer size, String category, String q) {
        int p = page == null || page < 0 ? 0 : page;
        int s = size == null || size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        String cat = category == null || category.isBlank()
            ? ""
            : BlogCategory.fromId(category).map(BlogCategory::id)
                .orElseThrow(() -> BusinessException.badRequest("Categoria inválida."));
        Page<BlogPost> result = repository.findVisible(
            BlogPost.VISIBLE_STATUSES, now(), cat, BlogText.searchTerm(q), PageRequest.of(p, s));
        return new BlogPostPage(
            result.getContent().stream().map(BlogService::toSummary).toList(),
            p, s, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BlogPostDetail get(String slug) {
        return toDetail(findVisible(slug));
    }

    /** Mesma categoria primeiro; completa com os mais recentes das outras categorias. */
    @Transactional(readOnly = true)
    public List<BlogPostSummary> related(String slug, Integer limit) {
        int n = limit == null || limit <= 0 ? 3 : Math.min(limit, MAX_RELATED);
        BlogPost post = findVisible(slug);
        Instant now = now();
        List<BlogPost> out = new ArrayList<>(repository.findVisibleInCategory(
            BlogPost.VISIBLE_STATUSES, now, post.getCategory(), post.getId(), PageRequest.of(0, n)));
        if (out.size() < n) {
            out.addAll(repository.findVisibleOutsideCategory(
                BlogPost.VISIBLE_STATUSES, now, post.getCategory(), post.getId(),
                PageRequest.of(0, n - out.size())));
        }
        return out.stream().map(BlogService::toSummary).toList();
    }

    /** Sitemap do blog: {@code /blog} + cada post visível (lastmod = updated_at). */
    @Transactional(readOnly = true)
    public String sitemapXml() {
        String base = emailConfig.getAppBaseUrl().replaceAll("/+$", "");
        StringBuilder xml = new StringBuilder()
            .append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n")
            .append("  <url>\n    <loc>").append(base).append("/blog</loc>\n")
            .append("    <changefreq>daily</changefreq>\n    <priority>0.8</priority>\n  </url>\n");
        repository.findVisible(BlogPost.VISIBLE_STATUSES, now(), "", "", PageRequest.of(0, SITEMAP_LIMIT))
            .forEach(p -> xml
                .append("  <url>\n    <loc>").append(base).append("/blog/").append(escapeXml(p.getSlug()))
                .append("</loc>\n    <lastmod>").append(p.getUpdatedAt().toString())
                .append("</lastmod>\n    <priority>0.6</priority>\n  </url>\n"));
        return xml.append("</urlset>\n").toString();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private BlogPost findVisible(String slug) {
        String s = slug == null ? "" : slug.trim().toLowerCase();
        return repository.findBySlug(s)
            .filter(p -> p.isVisibleAt(now()))
            .orElseThrow(() -> BusinessException.notFound("Artigo"));
    }

    private Instant now() {
        return Instant.now(clock);
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static BlogPostSummary toSummary(BlogPost p) {
        return new BlogPostSummary(
            p.getSlug(), p.getTitle(), p.getExcerpt(), p.getCoverUrl(),
            p.getCategory(), BlogCategory.labelOf(p.getCategory()),
            BlogText.tagsFromCsv(p.getTags()), p.getAuthorName(),
            p.getPublishedAt() == null ? null : p.getPublishedAt().toString(),
            p.getReadingMinutes());
    }

    static BlogPostDetail toDetail(BlogPost p) {
        return new BlogPostDetail(
            p.getSlug(), p.getTitle(), p.getExcerpt(), p.getContent(), p.getCoverUrl(),
            p.getCategory(), BlogCategory.labelOf(p.getCategory()),
            BlogText.tagsFromCsv(p.getTags()), p.getAuthorName(),
            p.getPublishedAt() == null ? null : p.getPublishedAt().toString(),
            p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString(),
            p.getReadingMinutes(), p.getSeoTitle(), p.getSeoDescription());
    }
}
