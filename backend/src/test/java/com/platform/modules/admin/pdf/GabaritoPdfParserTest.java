package com.platform.modules.admin.pdf;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GabaritoPdfParserTest {

    private final GabaritoPdfParser parser = new GabaritoPdfParser();

    /** Estrutura real do gabarito do INEP (2 colunas por área, com "Anulado"). */
    @Test
    void parsesTwoColumnGabaritoWithAnnulled() {
        String text = """
            2 dia
            CADERNO 5
            Amarelo
            Gabarito 2025
            CIENCIAS DA NATUREZA MATEMATICA E SUAS
            E SUAS TECNOLOGIAS TECNOLOGIAS
            QUESTAO GABARITO QUESTAO GABARITO
            91 C 136 C
            92 B 137 E
            100 A 145 B
            115 Anulado 160 A
            135 D 180 C
            """;

        GabaritoResult r = parser.parseText(text);

        // Ambas as colunas capturadas na mesma linha.
        assertThat(r.letterFor(91)).isEqualTo("C");
        assertThat(r.letterFor(136)).isEqualTo("C");
        assertThat(r.letterFor(92)).isEqualTo("B");
        assertThat(r.letterFor(137)).isEqualTo("E");
        assertThat(r.letterFor(100)).isEqualTo("A");
        assertThat(r.letterFor(160)).isEqualTo("A");
        assertThat(r.letterFor(180)).isEqualTo("C");

        // Anulada: sem letra, marcada como anulada.
        assertThat(r.isAnnulled(115)).isTrue();
        assertThat(r.letterFor(115)).isNull();

        // Não capturar "CADERNO 5" + "Amarelo" nem o ano como pares número→letra.
        assertThat(r.byNumber()).doesNotContainKey(5);
        assertThat(r.byNumber()).doesNotContainKey(2025);

        // 10 pares no total, menos 1 anulada (115) = 9 com letra válida.
        assertThat(r.answerCount()).isEqualTo(9);
    }

    @Test
    void toleratesLowercaseAnnulledAndExtraSpacing() {
        GabaritoResult r = parser.parseText("1   A\n2 b\n3   anulado\n4 D");
        assertThat(r.letterFor(1)).isEqualTo("A");
        assertThat(r.letterFor(2)).isEqualTo("B");
        assertThat(r.isAnnulled(3)).isTrue();
        assertThat(r.letterFor(4)).isEqualTo("D");
    }

    @Test
    void parsesLanguageRowsWithSeparateEnglishAndSpanish() {
        // Estrutura real do gabarito do Dia 1: questões 1–5 com colunas INGLÊS e ESPANHOL.
        String text = """
            1 dia
            CADERNO 1
            Gabarito 2024
            GABARITO
            QUESTAO GABARITO QUESTAO GABARITO
            INGLES ESPANHOL
            1 C C 46 C
            2 A D 47 E
            5 E A 50 B
            6 E 51 E
            """;

        GabaritoResult r = parser.parseText(text);

        // Q2: inglês A, espanhol D (letras diferentes) — o cerne da correção.
        assertThat(r.englishFor(2)).isEqualTo("A");
        assertThat(r.spanishFor(2)).isEqualTo("D");
        assertThat(r.englishFor(5)).isEqualTo("E");
        assertThat(r.spanishFor(5)).isEqualTo("A");

        // Coluna direita (46, 50, 51) e comuns (6) capturadas normalmente; Q6 não é língua.
        assertThat(r.letterFor(46)).isEqualTo("C");
        assertThat(r.letterFor(50)).isEqualTo("B");
        assertThat(r.letterFor(6)).isEqualTo("E");
        assertThat(r.englishFor(6)).isNull();
    }

    @Test
    void emptyOrNullTextYieldsEmptyResult() {
        assertThat(parser.parseText("").byNumber()).isEmpty();
        assertThat(parser.parseText(null).byNumber()).isEmpty();
    }
}
