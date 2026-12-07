package com.platform.modules.blog;

import com.platform.modules.blog.entity.BlogPost;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Blog público de ponta a ponta no H2 (perfil test): consultas JPQL reais, acesso sem login,
 * visibilidade por status/data, busca sem acento, relacionados e sitemap.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BlogPublicApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired BlogPostRepository repository;

    private void save(String slug, String title, String category, String status, Instant publishedAt) {
        repository.save(BlogPost.builder()
            .slug(slug).title(title).excerpt("Resumo de " + title).content("Texto do artigo.")
            .category(category).status(status).publishedAt(publishedAt).readingMinutes(3)
            .searchText(BlogText.searchText(title, "Resumo de " + title))
            .build());
    }

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    void emptyBlogReturnsEmptyPageAndSitemapWithOnlyBlog() throws Exception {
        mvc.perform(get("/api/public/blog/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(0))
            .andExpect(jsonPath("$.totalItems").value(0));

        mvc.perform(get("/api/public/blog/sitemap.xml"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("/blog</loc>")))
            .andExpect(content().string(not(containsString("/blog/"))));
    }

    @Test
    void onlyVisiblePostsAreListedNewestFirst_withFiltersAndSearch() throws Exception {
        Instant now = Instant.now();
        save("matematica-enem", "Matemática no ENEM", "enem", BlogPost.STATUS_PUBLISHED, now.minus(1, ChronoUnit.DAYS));
        save("cronograma", "Cronograma de estudos", "dicas", BlogPost.STATUS_PUBLISHED, now.minus(2, ChronoUnit.DAYS));
        save("agendado-passado", "Agendado que já saiu", "enem", BlogPost.STATUS_SCHEDULED, now.minus(1, ChronoUnit.HOURS));
        save("rascunho", "Rascunho secreto", "enem", BlogPost.STATUS_DRAFT, now.minus(3, ChronoUnit.DAYS));
        save("futuro", "Agendado no futuro", "enem", BlogPost.STATUS_SCHEDULED, now.plus(2, ChronoUnit.DAYS));

        mvc.perform(get("/api/public/blog/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalItems").value(3))
            .andExpect(jsonPath("$.items[*].slug").value(contains("agendado-passado", "matematica-enem", "cronograma")))
            .andExpect(jsonPath("$.items[0].content").doesNotExist());

        mvc.perform(get("/api/public/blog/posts").param("category", "dicas"))
            .andExpect(jsonPath("$.items[*].slug").value(contains("cronograma")));

        // Busca acento/caixa-insensível.
        mvc.perform(get("/api/public/blog/posts").param("q", "MATEMATICA"))
            .andExpect(jsonPath("$.items[*].slug").value(contains("matematica-enem")));

        mvc.perform(get("/api/public/blog/posts").param("category", "astrologia"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void detailIsPublicButDraftAndFutureAre404() throws Exception {
        Instant now = Instant.now();
        save("publicado", "Publicado", "enem", BlogPost.STATUS_PUBLISHED, now.minusSeconds(60));
        save("rascunho", "Rascunho", "enem", BlogPost.STATUS_DRAFT, now.minusSeconds(60));
        save("futuro", "Futuro", "enem", BlogPost.STATUS_SCHEDULED, now.plus(1, ChronoUnit.DAYS));

        mvc.perform(get("/api/public/blog/posts/publicado"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").value("Texto do artigo."))
            .andExpect(jsonPath("$.categoryLabel").value("ENEM"));
        mvc.perform(get("/api/public/blog/posts/rascunho")).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/blog/posts/futuro")).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/blog/posts/nao-existe")).andExpect(status().isNotFound());
    }

    @Test
    void relatedPrefersSameCategoryAndSitemapListsPosts() throws Exception {
        Instant now = Instant.now();
        save("base", "Base", "enem", BlogPost.STATUS_PUBLISHED, now.minus(1, ChronoUnit.DAYS));
        save("mesma", "Mesma categoria", "enem", BlogPost.STATUS_PUBLISHED, now.minus(5, ChronoUnit.DAYS));
        save("outra", "Outra categoria", "dicas", BlogPost.STATUS_PUBLISHED, now.minus(2, ChronoUnit.DAYS));

        mvc.perform(get("/api/public/blog/posts/base/related").param("limit", "3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].slug").value(contains("mesma", "outra")));

        mvc.perform(get("/api/public/blog/sitemap.xml"))
            .andExpect(content().string(containsString("/blog/base</loc>")))
            .andExpect(content().string(containsString("<lastmod>")));
    }

    @Test
    void adminEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/admin/blog/posts")).andExpect(status().is4xxClientError());
    }
}
