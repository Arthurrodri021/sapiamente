package com.platform.modules.admin.pdf;

import java.util.Map;
import java.util.Set;

/**
 * Gabarito extraído do PDF de respostas do INEP: mapa {@code número da questão → letra correta}.
 *
 * <p>No Dia 1, as questões de língua estrangeira (1–5) têm <b>duas</b> respostas — inglês e espanhol —
 * capturadas em {@link #english} e {@link #spanish}. Para as demais, use {@link #byNumber}.</p>
 *
 * @param byNumber número → letra ("A".."E") ou {@code "ANULADO"}; para 1–5, a resposta de inglês
 * @param annulled números marcados como "Anulado" no gabarito (sem alternativa correta)
 * @param english  número → letra da versão em inglês (só questões de língua estrangeira)
 * @param spanish  número → letra da versão em espanhol (só questões de língua estrangeira)
 */
public record GabaritoResult(
    Map<Integer, String> byNumber,
    Set<Integer> annulled,
    Map<Integer, String> english,
    Map<Integer, String> spanish
) {

    /** Letra correta da questão {@code n}, ou {@code null} se não houver (ou for anulada). */
    public String letterFor(int n) {
        return valid(byNumber.get(n));
    }

    /** Letra correta da versão em inglês da questão de língua {@code n}, ou {@code null}. */
    public String englishFor(int n) {
        return valid(english.get(n));
    }

    /** Letra correta da versão em espanhol da questão de língua {@code n}, ou {@code null}. */
    public String spanishFor(int n) {
        return valid(spanish.get(n));
    }

    public boolean isAnnulled(int n) {
        return annulled.contains(n);
    }

    /** Quantidade de questões com letra válida (exclui anuladas). */
    public int answerCount() {
        return (int) byNumber.values().stream().filter(v -> !"ANULADO".equals(v)).count();
    }

    private String valid(String v) {
        return (v == null || "ANULADO".equals(v)) ? null : v;
    }
}
