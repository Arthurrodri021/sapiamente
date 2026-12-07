package com.platform.modules.admin.pdf;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser do PDF de gabarito do INEP (LeitorPdf — cruzamento questão × acerto).
 *
 * <p>O gabarito é uma tabela {@code QUESTÃO | GABARITO} (frequentemente em 2 colunas por área, ex.:
 * Ciências da Natureza 91–135 e Matemática 136–180). Cada par {@code número letra} é independente na
 * ordem de leitura ({@code "91 C 136 C"} → 91→C, 136→C), então uma varredura global por
 * {@code (número)(letra)} reconstrói o mapa inteiro sem depender do layout das colunas.</p>
 *
 * <p>Reconhece {@code "Anulado"} (questão anulada, sem alternativa correta). O lookahead evita
 * falsos positivos como {@code "CADERNO 5 Amarelo"} (o "A" de Amarelo é seguido de letra).</p>
 */
@Slf4j
@Component
public class GabaritoPdfParser {

    /** número (1–3 dígitos) + espaço + ("Anulado" | uma letra A–E que não seja início de palavra). */
    private static final Pattern PAIR = Pattern.compile(
        "(\\d{1,3})\\s+(Anulado|[A-E])(?![\\p{L}])",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * Linha de questão de língua estrangeira do Dia 1: número + DUAS respostas (inglês e espanhol),
     * ex.: {@code "2 A D"}. Só as questões 1–5 têm esse formato; as demais são número + 1 letra.
     */
    private static final Pattern LANG_PAIR = Pattern.compile(
        "(\\d{1,3})\\s+(Anulado|[A-E])\\s+(Anulado|[A-E])(?![\\p{L}\\d])",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Faz o parse do gabarito, retornando número → letra. Lança {@link IOException} se o PDF não abrir. */
    public GabaritoResult parse(MultipartFile file) throws IOException {
        String text;
        try (PDDocument doc = Loader.loadPDF(file.getBytes())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            text = stripper.getText(doc);
        }
        return parseText(text);
    }

    /** Núcleo testável: extrai os pares número→letra de um texto já lido. */
    GabaritoResult parseText(String text) {
        Map<Integer, String> byNumber = new LinkedHashMap<>();
        TreeSet<Integer> annulled = new TreeSet<>();
        Map<Integer, String> english = new LinkedHashMap<>();
        Map<Integer, String> spanish = new LinkedHashMap<>();
        if (text == null) return new GabaritoResult(byNumber, annulled, english, spanish);

        // Primeiro as linhas de língua (número + 2 letras): inglês e espanhol separados.
        Matcher lm = LANG_PAIR.matcher(text);
        while (lm.find()) {
            int n = Integer.parseInt(lm.group(1));
            english.put(n, norm(lm.group(2)));
            spanish.put(n, norm(lm.group(3)));
        }

        // Depois a varredura simples (número + 1 letra) para todas as questões comuns.
        Matcher m = PAIR.matcher(text);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            String tok = norm(m.group(2));
            byNumber.put(n, tok);
            if ("ANULADO".equals(tok)) annulled.add(n);
        }
        return new GabaritoResult(byNumber, annulled, english, spanish);
    }

    private String norm(String token) {
        return token.equalsIgnoreCase("Anulado") ? "ANULADO" : token.toUpperCase(Locale.ROOT);
    }
}
