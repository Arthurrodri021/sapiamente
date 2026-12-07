package com.platform.modules.exams;

import com.platform.modules.exams.entity.Question;

import java.util.Locale;

/**
 * Classificação da língua estrangeira de uma questão para provas com seleção de língua
 * (ENEM/FUVEST — aluno escolhe inglês ou espanhol).
 *
 * <p>Convenção dos dados: as questões de língua estrangeira são marcadas por
 * {@code option_text} ("ingles"/"espanhol"), mantendo {@code language = 'pt_br'}. Por
 * robustez, também reconhecemos {@code language} = en/es e o sufixo do {@code question_code}
 * (_ING/_ESP). Questões neutras (tronco comum da prova) retornam {@code null}.
 */
public final class QuestionLanguageUtil {

    private QuestionLanguageUtil() {}

    /** "en" (inglês) | "es" (espanhol) | null (questão neutra/pt_br). */
    public static String foreignLanguageOf(Question q) {
        if (q == null) return null;
        return foreignLanguageOf(q.getLanguage(), q.getOptionText(), q.getQuestionCode());
    }

    /**
     * Mesma classificação a partir dos campos crus (usada no import, antes de a entidade existir):
     * {@code language} (en/es), {@code optionText} (ingles/espanhol) ou sufixo do {@code questionCode}.
     */
    public static String foreignLanguageOf(String language, String optionText, String questionCode) {
        String lang = norm(language);
        if (lang.equals("en")) return "en";
        if (lang.equals("es")) return "es";

        String ot = norm(optionText);
        if (ot.startsWith("ing") || ot.equals("en") || ot.equals("english")) return "en";
        if (ot.startsWith("esp") || ot.equals("es") || ot.equals("spanish")) return "es";

        String code = norm(questionCode);
        if (code.endsWith("_ing") || code.endsWith("-ing")) return "en";
        if (code.endsWith("_esp") || code.endsWith("-esp")) return "es";

        return null;
    }

    /** Mantém a questão se ela é neutra (null) ou é da língua escolhida. */
    public static boolean matchesSelection(Question q, String selectedLanguage) {
        String f = foreignLanguageOf(q);
        return f == null || f.equals(selectedLanguage);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
