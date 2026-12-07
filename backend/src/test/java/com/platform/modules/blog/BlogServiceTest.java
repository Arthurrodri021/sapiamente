package com.platform.modules.blog;

import com.platform.config.EmailConfig;
import com.platform.modules.blog.dto.BlogDtos.BlogPostPage;
import com.platform.modules.blog.dto.BlogDtos.BlogPostSummary;
import com.platform.modules.blog.entity.BlogPost;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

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
class BlogServiceTest {

    @Mock BlogPostRepository repository;
    BlogService service;

    @BeforeEach
    void setUp() {
        EmailConfig config = new EmailConfig();
        config.setAppBaseUrl("https://sapiamente.com/");
        service = new BlogService(repository, config);
    }

    private BlogPost post(String slug, String status, Instant publishedAt, String category) {
        return BlogPost.builder()
            .id(UUID.randomUUID()).slug(slug).title("Título " + slug).excerpt("Resumo")
            .content("conteúdo").category(category).tags("enem,redação")
            .status(status).publishedAt(publishedAt).readingMinutes(4)
            .build();
    }

    @Test
    void list_emptyBlogReturnsEmptyPageWithoutError() {
        when(repository.findVisible(any(), any(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(Page.empty(PageRequest.of(0, 12)));

        BlogPostPage page = service.list(null, null, null, null);

        assertThat(page.items()).isEmpty();
        assertThat(page.totalItems()).isZero();
        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(BlogService.DEFAULT_PAGE_SIZE);
    }

    @Test
    void list_onlyAsksForVisibleStatusesAndClampsSize() {
        BlogPost p = post("a", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(60), "enem");
        when(repository.findVisible(any(), any(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(p), PageRequest.of(0, 50), 1));

        BlogPostPage page = service.list(0, 500, "ENEM", "  Matemática  ");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<String>> statuses = ArgumentCaptor.forClass(java.util.Collection.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findVisible(statuses.capture(), any(), eq("enem"), eq("matematica"), pageable.capture());
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(BlogPost.STATUS_PUBLISHED, BlogPost.STATUS_SCHEDULED);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(BlogService.MAX_PAGE_SIZE);
        assertThat(page.items()).extracting(BlogPostSummary::slug).containsExactly("a");
        assertThat(page.items().get(0).tags()).containsExactly("enem", "redação");
        assertThat(page.items().get(0).categoryLabel()).isEqualTo("ENEM");
    }

    @Test
    void list_acceptsPlataformaCategory() {
        when(repository.findVisible(any(), any(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(Page.empty(PageRequest.of(0, 12)));

        service.list(0, 12, "plataforma", null);

        verify(repository).findVisible(any(), any(), eq("plataforma"), eq(""), any(Pageable.class));
        assertThat(BlogCategory.labelOf("plataforma")).isEqualTo("Usando a Sapiamente");
    }

    @Test
    void list_invalidCategoryIs400() {
        assertThatThrownBy(() -> service.list(0, 10, "astrologia", null))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> assertThat(((BusinessException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void get_publishedPostReturnsDetail() {
        BlogPost p = post("como-estudar", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(60), "dicas");
        when(repository.findBySlug("como-estudar")).thenReturn(Optional.of(p));

        assertThat(service.get("Como-Estudar").content()).isEqualTo("conteúdo");
    }

    @Test
    void get_unknownSlugIs404() {
        when(repository.findBySlug("nao-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("nao-existe"))
            .isInstanceOf(BusinessException.class)
            .satisfies(e -> assertThat(((BusinessException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void get_draftIs404() {
        when(repository.findBySlug("rascunho"))
            .thenReturn(Optional.of(post("rascunho", BlogPost.STATUS_DRAFT, Instant.now().minusSeconds(60), "enem")));

        assertThatThrownBy(() -> service.get("rascunho")).isInstanceOf(BusinessException.class);
    }

    @Test
    void get_scheduledInFutureIs404_butVisibleAfterDate() {
        Instant future = Instant.now().plus(2, ChronoUnit.DAYS);
        when(repository.findBySlug("agendado"))
            .thenReturn(Optional.of(post("agendado", BlogPost.STATUS_SCHEDULED, future, "enem")));
        assertThatThrownBy(() -> service.get("agendado")).isInstanceOf(BusinessException.class);

        when(repository.findBySlug("agendado-passado"))
            .thenReturn(Optional.of(post("agendado-passado", BlogPost.STATUS_SCHEDULED,
                Instant.now().minusSeconds(5), "enem")));
        assertThat(service.get("agendado-passado").slug()).isEqualTo("agendado-passado");
    }

    @Test
    void related_fillsWithOtherCategoriesWhenSameCategoryIsShort() {
        BlogPost p = post("base", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(60), "enem");
        when(repository.findBySlug("base")).thenReturn(Optional.of(p));
        when(repository.findVisibleInCategory(any(), any(), eq("enem"), eq(p.getId()), any()))
            .thenReturn(List.of(post("mesma", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(90), "enem")));
        when(repository.findVisibleOutsideCategory(any(), any(), eq("enem"), eq(p.getId()), any()))
            .thenReturn(List.of(
                post("outra-1", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(100), "dicas"),
                post("outra-2", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(120), "concursos")));

        List<BlogPostSummary> related = service.related("base", 3);

        assertThat(related).extracting(BlogPostSummary::slug).containsExactly("mesma", "outra-1", "outra-2");
        verify(repository).findVisibleOutsideCategory(any(), any(), eq("enem"), eq(p.getId()), eq(PageRequest.of(0, 2)));
    }

    @Test
    void sitemap_withNoPostsListsOnlyBlog() {
        when(repository.findVisible(any(), any(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(Page.empty());

        String xml = service.sitemapXml();

        assertThat(xml).contains("<loc>https://sapiamente.com/blog</loc>");
        assertThat(xml).doesNotContain("/blog/");
    }

    @Test
    void sitemap_listsVisiblePostsWithLastmod() {
        BlogPost p = post("dicas-enem", BlogPost.STATUS_PUBLISHED, Instant.now().minusSeconds(60), "enem");
        p.setUpdatedAt(Instant.parse("2026-10-20T10:00:00Z"));
        when(repository.findVisible(any(), any(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(p)));

        String xml = service.sitemapXml();

        assertThat(xml).contains("<loc>https://sapiamente.com/blog/dicas-enem</loc>");
        assertThat(xml).contains("<lastmod>2026-10-20T10:00:00Z</lastmod>");
    }

    @Test
    void blogText_normalizesSlugsAndReadingTime() {
        assertThat(BlogText.slugify("Como estudar Matemática no ENEM!")).isEqualTo("como-estudar-matematica-no-enem");
        assertThat(BlogText.searchTerm("Ação_100%")).isEqualTo("acao100");
        assertThat(BlogText.readingMinutes("")).isEqualTo(1);
        assertThat(BlogText.readingMinutes("palavra ".repeat(1000))).isEqualTo(5);
        assertThat(BlogText.cleanTags(List.of("ENEM", "enem", " ", "Redação"))).containsExactly("ENEM", "Redação");
    }
}
