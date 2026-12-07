package com.platform.modules.sections;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudySectionTest {

    @Test
    void resolve_porIdDaSecao_caseInsensitive() {
        assertThat(StudySection.resolve("ENEM")).isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolve("vestibular")).isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolve(" Concurso ")).isEqualTo(StudySection.CONCURSO);
    }

    @Test
    void resolve_porFamilia_mapeiaParaSecao() {
        assertThat(StudySection.resolve("FUVEST")).isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolve("unicamp")).isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolve("CEBRASPE")).isEqualTo(StudySection.CONCURSO);
        assertThat(StudySection.resolve("Revalida")).isEqualTo(StudySection.RESIDENCIA);
    }

    @Test
    void resolve_vazioOuDesconhecido_retornaNull() {
        assertThat(StudySection.resolve(null)).isNull();
        assertThat(StudySection.resolve("")).isNull();
        assertThat(StudySection.resolve("   ")).isNull();
        assertThat(StudySection.resolve("xyz")).isNull();
    }

    @Test
    void resolveFromExamTypes_primeiraFamiliaQueCasa() {
        assertThat(StudySection.resolveFromExamTypes(List.of("ENEM"))).isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolveFromExamTypes(List.of("DESCONHECIDA", "FUVEST")))
            .isEqualTo(StudySection.VESTIBULAR);
        assertThat(StudySection.resolveFromExamTypes(List.of("nada"))).isNull();
        assertThat(StudySection.resolveFromExamTypes(List.of())).isNull();
        assertThat(StudySection.resolveFromExamTypes(null)).isNull();
    }

    @Test
    void idFromExamTypes_retornaIdOuVazio() {
        // ENEM e FUVEST são Vestibular → mesma seção (mesma trilha).
        assertThat(StudySection.idFromExamTypes(List.of("ENEM"))).isEqualTo("VESTIBULAR");
        assertThat(StudySection.idFromExamTypes(List.of("FUVEST"))).isEqualTo("VESTIBULAR");
        assertThat(StudySection.idFromExamTypes(List.of("nada"))).isEmpty();
        assertThat(StudySection.idFromExamTypes(List.of())).isEmpty();
    }

    @Test
    void catalogo_temAsSecoesEsperadas() {
        // ENEM deixou de ser seção própria (virou família de Vestibular).
        assertThat(StudySection.values()).extracting(Enum::name)
            .containsExactly("VESTIBULAR", "CONCURSO", "OAB", "RESIDENCIA");
        assertThat(StudySection.VESTIBULAR.label()).isEqualTo("Vestibular");
        assertThat(StudySection.RESIDENCIA.label()).isEqualTo("Residência");
    }
}
