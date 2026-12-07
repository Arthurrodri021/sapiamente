package com.platform.modules.exams;

import com.platform.modules.exams.entity.Exam;

/**
 * Rótulo de origem de uma prova ("ENEM 2023"), usado tanto na Roleta (tag de origem da questão)
 * quanto na revisão admin (visualização de fonte/origem). Fonte única para evitar duplicação.
 */
public final class ExamOriginUtil {

    private ExamOriginUtil() {}

    /** "ENEM 2023" (tipo + ano), ou o nome da prova como fallback. */
    public static String originLabel(Exam e) {
        if (e == null) return "";
        String type = e.getExamType();
        if (type != null && !type.isBlank()) {
            return e.getYear() != null ? type + " " + e.getYear() : type;
        }
        return e.getName() != null ? e.getName() : "";
    }
}
