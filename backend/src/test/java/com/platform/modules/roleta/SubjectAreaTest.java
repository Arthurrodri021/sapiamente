package com.platform.modules.roleta;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SubjectAreaTest {

    @Test
    void humanas_incluiCienciasHumanasEGranulares() {
        assertThat(SubjectArea.resolve("Ciências Humanas e suas Tecnologias")).isEqualTo(SubjectArea.HUMANAS);
        assertThat(SubjectArea.resolve("Ciências Humanas")).isEqualTo(SubjectArea.HUMANAS);
        assertThat(SubjectArea.resolve("História")).isEqualTo(SubjectArea.HUMANAS);
        assertThat(SubjectArea.resolve("Geografia")).isEqualTo(SubjectArea.HUMANAS);
    }

    @Test
    void exatas_incluiMatematicaENatureza() {
        assertThat(SubjectArea.resolve("Matemática e suas Tecnologias")).isEqualTo(SubjectArea.EXATAS);
        assertThat(SubjectArea.resolve("Matemática")).isEqualTo(SubjectArea.EXATAS);
        assertThat(SubjectArea.resolve("Física")).isEqualTo(SubjectArea.EXATAS);
        assertThat(SubjectArea.resolve("Química")).isEqualTo(SubjectArea.EXATAS);
        assertThat(SubjectArea.resolve("Biologia")).isEqualTo(SubjectArea.EXATAS);
        assertThat(SubjectArea.resolve("Ciências da Natureza e suas Tecnologias")).isEqualTo(SubjectArea.EXATAS);
    }

    @Test
    void linguagens_incluiCodigosEArtes() {
        assertThat(SubjectArea.resolve("Linguagens, Códigos e suas Tecnologias")).isEqualTo(SubjectArea.LINGUAGENS);
        assertThat(SubjectArea.resolve("Linguagens e Códigos")).isEqualTo(SubjectArea.LINGUAGENS);
        assertThat(SubjectArea.resolve("Artes")).isEqualTo(SubjectArea.LINGUAGENS);
        assertThat(SubjectArea.resolve("Literatura")).isEqualTo(SubjectArea.LINGUAGENS);
    }

    @Test
    void naoClassificada_retornaNull() {
        assertThat(SubjectArea.resolve(null)).isNull();
        assertThat(SubjectArea.resolve("")).isNull();
        assertThat(SubjectArea.resolve("Disciplina Desconhecida")).isNull();
    }
}
