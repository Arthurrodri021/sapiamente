package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminBlogDtos.AdminBlogPostResponse;
import com.platform.modules.admin.dto.AdminBlogDtos.BlogPostRequest;
import com.platform.modules.blog.BlogPostRepository;
import com.platform.modules.blog.entity.BlogPost;
import com.platform.modules.storage.R2StorageService;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminBlogServiceTest {

    @Mock BlogPostRepository repository;
    @Mock R2StorageService r2;
    @InjectMocks AdminBlogService service;

    private BlogPostRequest req(String title, String slug, String status, Instant publishedAt) {
        return new BlogPostRequest(title, slug, "Resumo do artigo", "palavra ".repeat(450), null,
            "enem", List.of("enem", "ENEM", "redação"), "Equipe Sapiamente", status, publishedAt,
            null, null, null);
    }

    private void saveReturnsArgument() {
        when(repository.save(any(BlogPost.class))).thenAnswer(i -> {
            BlogPost p = i.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            return p;
        });
    }

    private BlogPost existing(UUID id, String status) {
        return BlogPost.builder().id(id).slug("existente").title("Existente").category("enem")
            .status(status).publishedAt(null).build();
    }

    @Test
    void create_generatesSlugComputesReadingTimeAndNormalizesSearch() {
        saveReturnsArgument();

        AdminBlogPostResponse resp = service.create(req("Como estudar Matemática", null, "DRAFT", null));

        ArgumentCaptor<BlogPost> captor = ArgumentCaptor.forClass(BlogPost.class);
        verify(repository).save(captor.capture());
        BlogPost saved = captor.getValue();
        assertThat(saved.getSlug()).isEqualTo("como-estudar-matematica");
        assertThat(saved.getReadingMinutes()).isEqualTo(2);
        assertThat(saved.getSearchText()).isEqualTo("como estudar matematica resumo do artigo");
        assertThat(saved.getTags()).isEqualTo("enem,redação");
        assertThat(saved.getStatus()).isEqualTo(BlogPost.STATUS_DRAFT);
        assertThat(resp.tags()).containsExactly("enem", "redação");
    }

    @Test
    void create_duplicateSlugIs409() {
        when(repository.existsBySlug("ja-existe")).thenReturn(true);

        assertThatThrownBy(() -> service.create(req("Qualquer", "ja-existe", "DRAFT", null)))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> assertThat(((BusinessException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(repository, never()).save(any());
    }

    @Test
    void update_duplicateSlugOnAnotherPostIs409() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existing(id, BlogPost.STATUS_DRAFT)));
        when(repository.existsBySlugAndIdNot("outro", id)).thenReturn(true);

        assertThatThrownBy(() -> service.update(id, req("Título", "outro", "DRAFT", null)))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> assertThat(((BusinessException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void create_invalidSlugIs400() {
        assertThatThrownBy(() -> service.create(req("Título", "Slug Com Espaço!", "DRAFT", null)))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> assertThat(((BusinessException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void create_invalidCategoryIs400() {
        BlogPostRequest bad = new BlogPostRequest("Título", null, null, "x", null, "astrologia",
            null, null, "DRAFT", null, null, null, null);
        assertThatThrownBy(() -> service.create(bad)).isInstanceOf(BusinessException.class);
    }

    @Test
    void create_publishedWithFutureDateBecomesScheduled() {
        saveReturnsArgument();
        Instant future = Instant.now().plus(3, ChronoUnit.DAYS);

        AdminBlogPostResponse resp = service.create(req("Agendado", null, "PUBLISHED", future));

        assertThat(resp.status()).isEqualTo(BlogPost.STATUS_SCHEDULED);
        assertThat(resp.effectiveStatus()).isEqualTo(BlogPost.STATUS_SCHEDULED);
    }

    @Test
    void create_scheduledWithoutDateIs400() {
        assertThatThrownBy(() -> service.create(req("Sem data", null, "SCHEDULED", null)))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void publish_setsPublishedAndDate() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existing(id, BlogPost.STATUS_DRAFT)));

        AdminBlogPostResponse resp = service.publish(id);

        assertThat(resp.status()).isEqualTo(BlogPost.STATUS_PUBLISHED);
        assertThat(resp.publishedAt()).isNotNull();
        verify(repository).save(any(BlogPost.class));
    }

    @Test
    void unpublish_backToDraft() {
        UUID id = UUID.randomUUID();
        BlogPost post = existing(id, BlogPost.STATUS_PUBLISHED);
        post.setPublishedAt(Instant.now().minusSeconds(60));
        when(repository.findById(id)).thenReturn(Optional.of(post));

        AdminBlogPostResponse resp = service.unpublish(id);

        assertThat(resp.status()).isEqualTo(BlogPost.STATUS_DRAFT);
        assertThat(post.isVisibleAt(Instant.now())).isFalse();
    }

    @Test
    void schedule_inThePastIs400() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existing(id, BlogPost.STATUS_DRAFT)));

        assertThatThrownBy(() -> service.schedule(id, Instant.now().minusSeconds(10)))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void delete_removesUploadedCoverFromR2() {
        UUID id = UUID.randomUUID();
        BlogPost post = existing(id, BlogPost.STATUS_DRAFT);
        String key = "blog/" + UUID.randomUUID() + ".webp";
        post.setCoverUrl("https://cdn.sapiamente.com/" + key);
        when(repository.findById(id)).thenReturn(Optional.of(post));

        service.delete(id);

        verify(repository).delete(post);
        verify(r2).delete(key);
    }

    @Test
    void uploadCover_rejectsNonImage() {
        MockMultipartFile file = new MockMultipartFile("file", "capa.jpg", "image/jpeg", "nao-e-imagem".getBytes());

        assertThatThrownBy(() -> service.uploadCover(file)).isInstanceOf(BusinessException.class);
        verify(r2, never()).put(anyString(), any(), anyString());
    }

    @Test
    void uploadCover_storesUnderBlogPrefix() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0};
        MockMultipartFile file = new MockMultipartFile("file", "capa.png", "image/png", png);
        when(r2.put(anyString(), any(), eq("image/png"))).thenAnswer(i -> "https://cdn/" + i.getArgument(0));

        var resp = service.uploadCover(file);

        assertThat(resp.key()).matches("blog/[0-9a-f\\-]{36}\\.png");
        assertThat(resp.url()).isEqualTo("https://cdn/" + resp.key());
    }
}
