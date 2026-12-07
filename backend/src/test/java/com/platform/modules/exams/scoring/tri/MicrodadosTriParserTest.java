package com.platform.modules.exams.scoring.tri;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class MicrodadosTriParserTest {

    private List<MicrodadosTriParser.Row> parse(String csv) throws Exception {
        MicrodadosTriParser parser = new MicrodadosTriParser(";", StandardCharsets.UTF_8);
        return parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void parsesByHeaderName_acceptsCommaDecimal() throws Exception {
        String csv = """
            CO_ITEM;TX_GABARITO;SG_AREA;NU_PARAM_A;NU_PARAM_B;NU_PARAM_C;IN_ITEM_ABAN
            12345;A;CN;1,23;0,45;0,18;0
            """;
        List<MicrodadosTriParser.Row> rows = parse(csv);

        assertThat(rows).hasSize(1);
        MicrodadosTriParser.Row r = rows.get(0);
        assertThat(r.itemCode()).isEqualTo("12345");
        assertThat(r.gabarito()).isEqualTo("A");
        assertThat(r.area()).isEqualTo("CN");
        assertThat(r.a()).isCloseTo(1.23, within(1e-9));
        assertThat(r.b()).isCloseTo(0.45, within(1e-9));
        assertThat(r.c()).isCloseTo(0.18, within(1e-9));
        assertThat(r.annulled()).isFalse();
    }

    @Test
    void columnOrderIndependent_andAnnulledFlag() throws Exception {
        String csv = """
            IN_ITEM_ABAN;TX_GABARITO;CO_ITEM;SG_AREA;NU_PARAM_C;NU_PARAM_B;NU_PARAM_A
            1;B;999;MT;;;
            """;
        MicrodadosTriParser.Row r = parse(csv).get(0);
        assertThat(r.itemCode()).isEqualTo("999");
        assertThat(r.annulled()).isTrue();
        assertThat(r.a()).isNull();
    }

    @Test
    void missingRequiredColumn_throws() {
        assertThatThrownBy(() -> parse("FOO;BAR\n1;2\n"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
