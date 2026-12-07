package com.platform.modules.exams.scoring.tri;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser do CSV de itens dos microdados do INEP (ITENS_PROVA_AAAA.csv), TRI_REGRAS §9.3.
 *
 * Casa as colunas <b>pelo nome do cabeçalho</b> (robusto à ordem variar entre anos):
 * {@code CO_ITEM, TX_GABARITO, SG_AREA, NU_PARAM_A/B/C, IN_ITEM_ABAN}. Defaults: separador
 * {@code ;}, encoding ISO-8859-1, decimal com ponto OU vírgula. Não promove status nem valida
 * regras de negócio — só lê (a classificação fica no serviço de import).
 */
public final class MicrodadosTriParser {

    /** Uma linha de item do CSV de microdados. */
    public record Row(String itemCode, String gabarito, String area, Double a, Double b, Double c, boolean annulled) {}

    private final String separator;
    private final Charset charset;

    public MicrodadosTriParser() {
        this(";", Charset.forName("ISO-8859-1"));
    }

    public MicrodadosTriParser(String separator, Charset charset) {
        this.separator = separator;
        this.charset = charset;
    }

    public List<Row> parse(InputStream in) throws IOException {
        List<Row> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, charset))) {
            String header = reader.readLine();
            if (header == null) {
                return rows;
            }
            Map<String, Integer> col = indexHeader(header);
            requireColumns(col, "CO_ITEM", "TX_GABARITO");

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] f = splitLine(line);
                String itemCode = get(f, col, "CO_ITEM");
                if (itemCode == null || itemCode.isBlank()) continue;

                rows.add(new Row(
                    itemCode.trim(),
                    get(f, col, "TX_GABARITO"),
                    get(f, col, "SG_AREA"),
                    parseDecimal(get(f, col, "NU_PARAM_A")),
                    parseDecimal(get(f, col, "NU_PARAM_B")),
                    parseDecimal(get(f, col, "NU_PARAM_C")),
                    "1".equals(trimmed(get(f, col, "IN_ITEM_ABAN")))
                ));
            }
        }
        return rows;
    }

    private Map<String, Integer> indexHeader(String header) {
        Map<String, Integer> col = new HashMap<>();
        String[] cells = splitLine(header);
        for (int i = 0; i < cells.length; i++) {
            col.put(cells[i].trim().toUpperCase().replace("﻿", ""), i);
        }
        return col;
    }

    private void requireColumns(Map<String, Integer> col, String... required) {
        for (String r : required) {
            if (!col.containsKey(r)) {
                throw new IllegalArgumentException("Coluna obrigatória ausente no CSV: " + r);
            }
        }
    }

    private String[] splitLine(String line) {
        // Split simples pelo separador; as colunas usadas (códigos/números) não contêm o separador.
        return line.split(java.util.regex.Pattern.quote(separator), -1);
    }

    private String get(String[] fields, Map<String, Integer> col, String name) {
        Integer idx = col.get(name);
        if (idx == null || idx >= fields.length) return null;
        String v = fields[idx];
        return v == null ? null : v.trim();
    }

    private String trimmed(String s) {
        return s == null ? null : s.trim();
    }

    /** Aceita decimal com ponto ou vírgula; vazio/inválido → null. */
    private Double parseDecimal(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Double.parseDouble(raw.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
