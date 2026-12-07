package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminBlogDtos.AdminBlogPostResponse;
import com.platform.modules.admin.dto.AdminBlogDtos.BlogPostRequest;
import com.platform.modules.admin.dto.AdminBlogDtos.CoverUploadResponse;
import com.platform.modules.blog.BlogCategory;
import com.platform.modules.blog.BlogPostRepository;
import com.platform.modules.blog.BlogText;
import com.platform.modules.blog.entity.BlogPost;
import com.platform.modules.storage.R2StorageService;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.image.ImageValidation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Administração do blog (somente ADMIN): CRUD, publicar/despublicar/agendar e upload de capa. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminBlogService {

    private static final String COVER_PREFIX = "blog/";

    private final BlogPostRepository repository;
    private final R2StorageService r2;

    @Transactional(readOnly = true)
    public List<AdminBlogPostResponse> list() {
        return repository.findAllByOrderByUpdatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AdminBlogPostResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public AdminBlogPostResponse create(BlogPostRequest req) {
        String slug = resolveSlug(req.slug(), req.title());
        if (repository.existsBySlug(slug)) {
            throw BusinessException.conflict("Já existe um artigo com o slug " + slug);
        }
        BlogPost post = new BlogPost();
        apply(post, req, slug);
        post = repository.save(post);
        log.info("event=admin_blog_post_created id={} slug={} status={}", post.getId(), slug, post.getStatus());
        return toResponse(post);
    }

    @Transactional
    public AdminBlogPostResponse update(UUID id, BlogPostRequest req) {
        BlogPost post = find(id);
        String slug = resolveSlug(req.slug(), req.title());
        if (repository.existsBySlugAndIdNot(slug, id)) {
            throw BusinessException.conflict("Já existe um artigo com o slug " + slug);
        }
        apply(post, req, slug);
        post.setUpdatedAt(Instant.now());
        repository.save(post);
        log.info("event=admin_blog_post_updated id={} slug={} status={}", id, slug, post.getStatus());
        return toResponse(post);
    }

    @Transactional
    public void delete(UUID id) {
        BlogPost post = find(id);
        String coverKey = coverKey(post.getCoverUrl());
        repository.delete(post);
        if (coverKey != null) {
            try {
                r2.delete(coverKey);
            } catch (RuntimeException e) {
                log.warn("event=admin_blog_cover_delete_failed key={} error={}", coverKey, e.getMessage());
            }
        }
        log.info("event=admin_blog_post_deleted id={} slug={}", id, post.getSlug());
    }

    /** Publica agora (data no futuro/ausente vira "agora"). */
    @Transactional
    public AdminBlogPostResponse publish(UUID id) {
        BlogPost post = find(id);
        Instant now = Instant.now();
        if (post.getPublishedAt() == null || post.getPublishedAt().isAfter(now)) post.setPublishedAt(now);
        post.setStatus(BlogPost.STATUS_PUBLISHED);
        post.setUpdatedAt(now);
        repository.save(post);
        log.info("event=admin_blog_post_published id={}", id);
        return toResponse(post);
    }

    /** Volta para rascunho (sai do ar; a data de publicação é mantida). */
    @Transactional
    public AdminBlogPostResponse unpublish(UUID id) {
        BlogPost post = find(id);
        post.setStatus(BlogPost.STATUS_DRAFT);
        post.setUpdatedAt(Instant.now());
        repository.save(post);
        log.info("event=admin_blog_post_unpublished id={}", id);
        return toResponse(post);
    }

    /** Agenda a publicação para {@code publishedAt} (precisa ser no futuro). */
    @Transactional
    public AdminBlogPostResponse schedule(UUID id, Instant publishedAt) {
        BlogPost post = find(id);
        if (publishedAt == null || !publishedAt.isAfter(Instant.now())) {
            throw BusinessException.badRequest("A data de agendamento deve estar no futuro.");
        }
        post.setPublishedAt(publishedAt);
        post.setStatus(BlogPost.STATUS_SCHEDULED);
        post.setUpdatedAt(Instant.now());
        repository.save(post);
        log.info("event=admin_blog_post_scheduled id={} at={}", id, publishedAt);
        return toResponse(post);
    }

    /** Sobe a capa para o R2 em {@code blog/<uuid>.<ext>} (validada por magic bytes). */
    public CoverUploadResponse uploadCover(MultipartFile file) {
        if (file == null || file.isEmpty()) throw BusinessException.badRequest("Envie uma imagem.");
        if (file.getSize() > R2StorageService.MAX_IMAGE_BYTES) {
            throw BusinessException.badRequest("A capa deve ter no máximo 5 MB.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw BusinessException.badRequest("Não foi possível ler a imagem.");
        }
        String contentType = ImageValidation.detectContentType(bytes);
        if (contentType == null) {
            throw BusinessException.badRequest("Formato inválido. Use JPEG, PNG ou WebP.");
        }
        String key = COVER_PREFIX + UUID.randomUUID() + "." + ImageValidation.extensionFor(contentType);
        String url = r2.put(key, bytes, contentType);
        log.info("event=admin_blog_cover_uploaded key={} size_bytes={}", key, bytes.length);
        return new CoverUploadResponse(url, key);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private BlogPost find(UUID id) {
        return repository.findById(id).orElseThrow(() -> BusinessException.notFound("Artigo"));
    }

    private void apply(BlogPost post, BlogPostRequest req, String slug) {
        String category = BlogCategory.fromId(req.category()).map(BlogCategory::id)
            .orElseThrow(() -> BusinessException.badRequest("Categoria inválida."));
        String title = req.title().trim();
        String excerpt = blankToNull(req.excerpt());
        String content = req.content() == null ? "" : req.content();

        post.setSlug(slug);
        post.setTitle(title);
        post.setExcerpt(excerpt);
        post.setContent(content);
        post.setCoverUrl(blankToNull(req.coverUrl()));
        post.setCategory(category);
        post.setTags(BlogText.tagsToCsv(req.tags()));
        post.setAuthorName(blankToNull(req.authorName()));
        post.setSeoTitle(blankToNull(req.seoTitle()));
        post.setSeoDescription(blankToNull(req.seoDescription()));
        post.setReadingMinutes(req.readingMinutes() != null && req.readingMinutes() >= 1
            ? req.readingMinutes()
            : BlogText.readingMinutes(content));
        post.setSearchText(BlogText.searchText(title, excerpt));
        applyStatus(post, req.status(), req.publishedAt());
    }

    /**
     * PUBLISHED sem data = agora; PUBLISHED com data futura = SCHEDULED. SCHEDULED exige data
     * (no passado = publicado). DRAFT mantém a data informada (pode ser nula).
     */
    private void applyStatus(BlogPost post, String rawStatus, Instant publishedAt) {
        String status = rawStatus == null || rawStatus.isBlank()
            ? BlogPost.STATUS_DRAFT : rawStatus.trim().toUpperCase();
        if (!BlogPost.STATUSES.contains(status)) {
            throw BusinessException.badRequest("Status inválido. Use DRAFT, PUBLISHED ou SCHEDULED.");
        }
        Instant now = Instant.now();
        switch (status) {
            case BlogPost.STATUS_PUBLISHED -> {
                Instant at = publishedAt == null ? now : publishedAt;
                post.setPublishedAt(at);
                post.setStatus(at.isAfter(now) ? BlogPost.STATUS_SCHEDULED : BlogPost.STATUS_PUBLISHED);
            }
            case BlogPost.STATUS_SCHEDULED -> {
                if (publishedAt == null) {
                    throw BusinessException.badRequest("Informe a data de publicação para agendar.");
                }
                post.setPublishedAt(publishedAt);
                post.setStatus(publishedAt.isAfter(now) ? BlogPost.STATUS_SCHEDULED : BlogPost.STATUS_PUBLISHED);
            }
            default -> {
                post.setPublishedAt(publishedAt);
                post.setStatus(BlogPost.STATUS_DRAFT);
            }
        }
    }

    private String resolveSlug(String rawSlug, String title) {
        String slug = rawSlug == null || rawSlug.isBlank()
            ? BlogText.slugify(title)
            : rawSlug.trim().toLowerCase();
        if (slug.isEmpty() || slug.length() > BlogText.SLUG_MAX || !BlogText.SLUG_PATTERN.matcher(slug).matches()) {
            throw BusinessException.badRequest(
                "Slug inválido. Use letras minúsculas, números e hífens (ex.: como-estudar-para-o-enem).");
        }
        return slug;
    }

    /** Key do R2 de uma capa enviada pelo admin ({@code .../blog/<arquivo>}); null se for URL externa. */
    static String coverKey(String coverUrl) {
        if (coverUrl == null) return null;
        int i = coverUrl.lastIndexOf(COVER_PREFIX);
        if (i < 0) return null;
        String key = coverUrl.substring(i);
        return key.matches("blog/[0-9a-f\\-]{36}\\.(jpg|png|webp)") ? key : null;
    }

    private String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private AdminBlogPostResponse toResponse(BlogPost p) {
        String effective = BlogPost.STATUS_SCHEDULED.equals(p.getStatus()) && p.isVisibleAt(Instant.now())
            ? BlogPost.STATUS_PUBLISHED : p.getStatus();
        return new AdminBlogPostResponse(
            p.getId() == null ? null : p.getId().toString(),
            p.getSlug(), p.getTitle(), p.getExcerpt(), p.getContent(), p.getCoverUrl(),
            p.getCategory(), BlogCategory.labelOf(p.getCategory()),
            BlogText.tagsFromCsv(p.getTags()), p.getAuthorName(),
            p.getStatus(), effective,
            p.getPublishedAt() == null ? null : p.getPublishedAt().toString(),
            p.getReadingMinutes(), p.getSeoTitle(), p.getSeoDescription(),
            p.getCreatedAt() == null ? null : p.getCreatedAt().toString(),
            p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString());
    }
}
