package com.platform.modules.roleta;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Áreas da roleta (3): LINGUAGENS, HUMANAS, EXATAS. Resolve a área a partir do nome da
 * disciplina (subject) por palavras-chave acento-insensíveis — os dados têm rótulos granulares
 * (Física, História…) e nomes de área ENEM inteiros ("Matemática e suas Tecnologias"…).
 */
public enum SubjectArea {
    LINGUAGENS,
    HUMANAS,
    EXATAS;

    private static final List<String> HUMANAS_KW = List.of(
        "humanas", "historia", "geografia", "filosofia", "sociologia", "atualidades");
    private static final List<String> EXATAS_KW = List.of(
        "matematica", "fisica", "quimica", "biologia", "natureza", "exatas", "calculo", "geometria");
    private static final List<String> LINGUAGENS_KW = List.of(
        "linguagens", "codigos", "lingua", "portugues", "literatura", "redacao",
        "artes", "ingles", "espanhol", "interpretacao", "texto");

    /** Retorna a área da disciplina, ou {@code null} quando não casa com nenhuma. */
    public static SubjectArea resolve(String subject) {
        if (subject == null || subject.isBlank()) return null;
        String s = normalize(subject);
        // Humanas antes de Exatas: "Ciências Humanas" x "Ciências da Natureza" compartilham "ciencias".
        if (matches(s, HUMANAS_KW)) return HUMANAS;
        if (matches(s, EXATAS_KW)) return EXATAS;
        if (matches(s, LINGUAGENS_KW)) return LINGUAGENS;
        return null;
    }

    private static boolean matches(String normalized, List<String> keywords) {
        return keywords.stream().anyMatch(normalized::contains);
    }

    private static String normalize(String value) {
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase(Locale.ROOT);
    }
}
