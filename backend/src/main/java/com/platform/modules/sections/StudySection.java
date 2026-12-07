package com.platform.modules.sections;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Seção de estudo (PD-3): categoria que agrupa uma ou mais famílias de {@code exam_type}.
 * Ex.: VESTIBULAR agrupa ENEM, FUVEST, UNICAMP, etc. (ENEM e FUVEST são vestibular → mesma trilha);
 * OAB, Residência e Concurso têm as suas.
 *
 * <p>Modelo sem entidade nova (decisão da PD-3): o catálogo e o mapeamento seção→famílias vivem
 * aqui, no código (espelha o {@link com.platform.modules.roleta.SubjectArea}). A seção escolhida
 * pelo usuário é guardada em {@code user_preferences.preferred_exam_type} (reuso, sem migração) e
 * ISOLA a trilha "main" do Início/Trilha: só as trilhas da seção do usuário aparecem. Hoje só há
 * conteúdo de ENEM (dentro de Vestibular); as demais seções ficam prontas (forward-looking).
 */
public enum StudySection {
    VESTIBULAR("Vestibular", List.of("VESTIBULAR", "ENEM", "FUVEST", "UNICAMP", "UNESP", "UERJ", "UFPR", "PUC")),
    CONCURSO("Concurso", List.of("CONCURSO", "CESPE", "CEBRASPE", "FGV", "VUNESP")),
    OAB("OAB", List.of("OAB")),
    RESIDENCIA("Residência", List.of("RESIDENCIA", "REVALIDA"));

    private final String label;
    /** Famílias de {@code exam_type} que pertencem a esta seção (comparadas normalizadas). */
    private final List<String> families;

    StudySection(String label, List<String> families) {
        this.label = label;
        this.families = families;
    }

    public String id() {
        return name();
    }

    public String label() {
        return label;
    }

    public List<String> families() {
        return families;
    }

    /**
     * Resolve uma seção a partir de um valor guardado: aceita tanto o id da seção
     * ({@code ENEM}, {@code VESTIBULAR}...) quanto uma família ({@code FUVEST} → {@code VESTIBULAR}).
     * Vazio, nulo ou desconhecido → {@code null}.
     */
    public static StudySection resolve(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = normalize(value);
        for (StudySection s : values()) {
            if (normalize(s.name()).equals(v)) {
                return s;
            }
        }
        for (StudySection s : values()) {
            for (String family : s.families) {
                if (normalize(family).equals(v)) {
                    return s;
                }
            }
        }
        return null;
    }

    /** Seção de uma trilha a partir das famílias de prova presentes nela (a primeira que casar). */
    public static StudySection resolveFromExamTypes(List<String> examTypes) {
        if (examTypes == null) {
            return null;
        }
        for (String examType : examTypes) {
            StudySection s = resolve(examType);
            if (s != null) {
                return s;
            }
        }
        return null;
    }

    /** Id da seção de uma trilha a partir das famílias, ou {@code ""} quando não classificável. */
    public static String idFromExamTypes(List<String> examTypes) {
        StudySection s = resolveFromExamTypes(examTypes);
        return s != null ? s.id() : "";
    }

    private static String normalize(String value) {
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase(Locale.ROOT).trim();
    }
}
