package com.platform.modules.blog;

import java.util.Arrays;
import java.util.Optional;

/**
 * Catálogo fixo de categorias do blog. Espelhado no frontend em
 * {@code modules/blog/blog.model.ts} (BLOG_CATEGORIES) — manter os dois em sincronia.
 */
public enum BlogCategory {
    DICAS("dicas", "Dicas de estudo"),
    ENEM("enem", "ENEM"),
    VESTIBULARES("vestibulares", "Vestibulares"),
    CONCURSOS("concursos", "Concursos"),
    NOVIDADES("novidades", "Novidades"),
    PLATAFORMA("plataforma", "Usando a Sapiamente");

    private final String id;
    private final String label;

    BlogCategory(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String id() { return id; }
    public String label() { return label; }

    public static Optional<BlogCategory> fromId(String id) {
        if (id == null) return Optional.empty();
        String v = id.trim().toLowerCase();
        return Arrays.stream(values()).filter(c -> c.id.equals(v)).findFirst();
    }

    public static String labelOf(String id) {
        return fromId(id).map(BlogCategory::label).orElse(id);
    }
}
