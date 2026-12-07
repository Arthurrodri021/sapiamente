package com.platform.modules.blog;

import com.platform.modules.blog.entity.BlogPost;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BlogPostRepository extends JpaRepository<BlogPost, UUID> {

    Optional<BlogPost> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, UUID id);
    List<BlogPost> findAllByOrderByUpdatedAtDesc();

    /**
     * Posts visíveis ao público, mais recentes primeiro. {@code category}/{@code q} vazios = sem
     * filtro (string vazia em vez de null evita o "could not determine data type" do Postgres).
     * {@code q} já vem normalizado (minúsculas, sem acento) e casa com {@code searchText}.
     */
    @Query("SELECT p FROM BlogPost p WHERE p.status IN :statuses AND p.publishedAt <= :now "
        + "AND (:category = '' OR p.category = :category) "
        + "AND (:q = '' OR p.searchText LIKE CONCAT('%', :q, '%')) "
        + "ORDER BY p.publishedAt DESC")
    Page<BlogPost> findVisible(@Param("statuses") Collection<String> statuses,
                               @Param("now") Instant now,
                               @Param("category") String category,
                               @Param("q") String q,
                               Pageable pageable);

    /** Visíveis de uma categoria, exceto o próprio post (relacionados). */
    @Query("SELECT p FROM BlogPost p WHERE p.status IN :statuses AND p.publishedAt <= :now "
        + "AND p.category = :category AND p.id <> :excludeId ORDER BY p.publishedAt DESC")
    List<BlogPost> findVisibleInCategory(@Param("statuses") Collection<String> statuses,
                                         @Param("now") Instant now,
                                         @Param("category") String category,
                                         @Param("excludeId") UUID excludeId,
                                         Pageable pageable);

    /** Visíveis de OUTRAS categorias, exceto o próprio post (completa os relacionados). */
    @Query("SELECT p FROM BlogPost p WHERE p.status IN :statuses AND p.publishedAt <= :now "
        + "AND p.category <> :category AND p.id <> :excludeId ORDER BY p.publishedAt DESC")
    List<BlogPost> findVisibleOutsideCategory(@Param("statuses") Collection<String> statuses,
                                              @Param("now") Instant now,
                                              @Param("category") String category,
                                              @Param("excludeId") UUID excludeId,
                                              Pageable pageable);
}
