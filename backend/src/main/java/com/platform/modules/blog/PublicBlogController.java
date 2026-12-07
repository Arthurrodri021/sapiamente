package com.platform.modules.blog;

import com.platform.modules.blog.dto.BlogDtos.BlogPostDetail;
import com.platform.modules.blog.dto.BlogDtos.BlogPostPage;
import com.platform.modules.blog.dto.BlogDtos.BlogPostSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Blog público — leitura sem login ({@code /api/public/**} é permitAll no SecurityConfig). */
@RestController
@RequestMapping("/api/public/blog")
@RequiredArgsConstructor
@Tag(name = "Blog (público)", description = "Artigos do blog, sem login")
public class PublicBlogController {

    private final BlogService blogService;

    @GetMapping("/posts")
    @Operation(summary = "Listar artigos publicados (paginado; filtro por categoria e busca)")
    public ResponseEntity<BlogPostPage> list(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer size,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String q
    ) {
        return ResponseEntity.ok(blogService.list(page, size, category, q));
    }

    @GetMapping("/posts/{slug}")
    @Operation(summary = "Artigo publicado pelo slug (404 se rascunho/agendado/inexistente)")
    public ResponseEntity<BlogPostDetail> get(@PathVariable String slug) {
        return ResponseEntity.ok(blogService.get(slug));
    }

    @GetMapping("/posts/{slug}/related")
    @Operation(summary = "Artigos relacionados (mesma categoria primeiro)")
    public ResponseEntity<List<BlogPostSummary>> related(@PathVariable String slug,
                                                         @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(blogService.related(slug, limit));
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    @Operation(summary = "Sitemap do blog (/blog + artigos publicados)")
    public ResponseEntity<String> sitemap() {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).body(blogService.sitemapXml());
    }
}
