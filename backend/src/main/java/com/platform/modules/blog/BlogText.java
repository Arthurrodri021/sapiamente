package com.platform.modules.blog;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/** Helpers de texto do blog: normalização para busca, slug, tags CSV e tempo de leitura. */
public final class BlogText {

    private BlogText() {}

    public static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    public static final int SLUG_MAX = 160;
    public static final int MAX_TAGS = 10;
    private static final int WORDS_PER_MINUTE = 200;

    /** Minúsculas, sem acento, espaços colapsados — usado na busca acento/caixa-insensível. */
    public static String normalize(String s) {
        if (s == null) return "";
        String noAccents = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase().replaceAll("\\s+", " ").trim();
    }

    /** Termo de busca normalizado, sem curingas do LIKE ({@code %}/{@code _}). */
    public static String searchTerm(String q) {
        return normalize(q).replace("%", "").replace("_", "").trim();
    }

    /** Texto indexado da busca: título + resumo (cabe em 800 chars). */
    public static String searchText(String title, String excerpt) {
        String text = normalize(title) + " " + normalize(excerpt);
        text = text.trim();
        return text.length() > 800 ? text.substring(0, 800) : text;
    }

    /** "Como estudar Matemática no ENEM!" → "como-estudar-matematica-no-enem". */
    public static String slugify(String s) {
        String slug = normalize(s).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (slug.length() > SLUG_MAX) slug = slug.substring(0, SLUG_MAX).replaceAll("-+$", "");
        return slug;
    }

    /** Tags limpas, sem duplicatas (case-insensitive), no máximo {@link #MAX_TAGS}. */
    public static List<String> cleanTags(List<String> tags) {
        if (tags == null) return List.of();
        LinkedHashSet<String> seenLower = new LinkedHashSet<>();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String t : tags) {
            if (t == null) continue;
            String v = t.replace(",", " ").trim().replaceAll("\\s+", " ");
            if (v.isEmpty() || v.length() > 40) continue;
            if (seenLower.add(v.toLowerCase())) out.add(v);
            if (out.size() >= MAX_TAGS) break;
        }
        return List.copyOf(out);
    }

    public static String tagsToCsv(List<String> tags) {
        List<String> clean = cleanTags(tags);
        return clean.isEmpty() ? null : String.join(",", clean);
    }

    public static List<String> tagsFromCsv(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(t -> !t.isEmpty()).toList();
    }

    /** ≈200 palavras/minuto, mínimo 1. */
    public static int readingMinutes(String content) {
        if (content == null || content.isBlank()) return 1;
        long words = Arrays.stream(content.trim().split("\\s+")).filter(w -> !w.isBlank()).count();
        return (int) Math.max(1, Math.round(words / (double) WORDS_PER_MINUTE));
    }
}
