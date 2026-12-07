package com.platform.modules.admin.pdf;

import com.platform.modules.admin.dto.ImportExamRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripperByArea;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extração mecânica de provas em PDF (LeitorPdf — Fase 1).
 *
 * <p>Transforma um PDF bruto num rascunho {@link ImportExamRequest} para revisão humana, sem
 * depender de LLM: extrai o texto (ordenado por posição, para lidar com o layout de 2 colunas do
 * ENEM), segmenta em questões por heurística ("QUESTÃO N" + alternativas A–E sequenciais) e extrai
 * as imagens embutidas (best-effort, deduplicadas por conteúdo).</p>
 *
 * <p><b>Escopo desta fase:</b> o gabarito não é extraído (não está no PDF da prova), fórmulas não são
 * convertidas para {@code |math|} e a associação imagem↔questão é manual. Tudo isso é sinalizado como
 * aviso e resolvido na tela de revisão. Se nenhuma questão for segmentada, o chamador deve cair no
 * fluxo {@code REVIEW_REQUIRED}.</p>
 */
@Slf4j
@Component
public class PdfExamExtractor {

    /** Início de uma questão: "QUESTÃO 01", "Questao 1", etc. */
    private static final Pattern QUESTION_START =
        Pattern.compile("^\\s*quest[aã]o\\s+(\\d{1,3})\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Marcador de alternativa no início da linha: "A)", "(A)", "A.", "A -", "A texto". Grupo 1 = letra, grupo 2 = resto. */
    private static final Pattern ALT_MARKER =
        Pattern.compile("^\\s*\\(?([A-Ea-e])[)\\.\\-–:]?\\s+(.+)$");

    /** Símbolos que sugerem fórmula/expressão a converter para |math| na revisão. */
    private static final Pattern FORMULA_HINT =
        Pattern.compile("[√∑∏∫≤≥≠±×÷πθΔΩµ°²³½¼¾]");

    private static final int MAX_IMAGES = 60;
    private static final int MIN_IMAGE_SIDE = 64; // ignora ícones/bullets/decorações

    /**
     * Extrai o conteúdo do PDF num rascunho de importação.
     *
     * @param file     PDF enviado
     * @param examName nome sugerido para a prova (normalmente o nome do arquivo sem extensão)
     * @return o rascunho {@link ImportExamRequest}, as imagens extraídas e os avisos de qualidade
     * @throws IOException se o PDF não puder ser lido (criptografado, corrompido, não-PDF)
     */
    public PdfExtractionResult extract(MultipartFile file, String examName) throws IOException {
        byte[] bytes = file.getBytes();
        List<String> warnings = new ArrayList<>();
        String text;
        List<ExtractedImage> images = new ArrayList<>();

        try (PDDocument doc = Loader.loadPDF(bytes)) {
            text = stripWatermark(extractTwoColumnText(doc));
            images = extractImages(doc, slug(examName), warnings);
        }

        List<ImportExamRequest.Question> questions = segment(text, warnings);
        ImportExamRequest.Exam exam = new ImportExamRequest.Exam(
            null, examName, null, null, null, null, null, false);

        return new PdfExtractionResult(new ImportExamRequest(exam, questions), images, warnings);
    }

    // ── Extração de texto por colunas ───────────────────────────────────────────

    /**
     * Lê o texto respeitando o layout de 2 colunas (ENEM/vestibulares): cada página é dividida ao
     * meio e as regiões esquerda e direita são extraídas separadamente, na ordem esquerda→direita.
     * Sem isso o {@code PDFTextStripper} intercala as duas colunas (linhas de mesmo "y"), embaralhando
     * enunciados e alternativas de questões diferentes.
     *
     * <p>Trade-off conhecido: conteúdo que ocupa a largura inteira (textos-base longos) pode ser
     * cortado ao meio — resolvido na revisão. Páginas de uma coluna só (todo o texto de um lado) não
     * são afetadas: a região oposta fica vazia.</p>
     */
    private String extractTwoColumnText(PDDocument doc) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (PDPage page : doc.getPages()) {
            PDRectangle box = page.getCropBox();
            float w = box.getWidth();
            float h = box.getHeight();
            float mid = w / 2f;

            PDFTextStripperByArea area = new PDFTextStripperByArea();
            area.setSortByPosition(true);
            area.addRegion("left", new Rectangle2D.Float(0, 0, mid, h));
            area.addRegion("right", new Rectangle2D.Float(mid, 0, w - mid, h));
            area.extractRegions(page);

            String left = area.getTextForRegion("left");
            String right = area.getTextForRegion("right");
            if (left != null && !left.isBlank()) sb.append(left).append('\n');
            if (right != null && !right.isBlank()) sb.append(right).append('\n');
        }
        return sb.toString();
    }

    /**
     * Remove a marca d'água/rodapé do caderno do INEP que polui enunciados e alternativas: a repetição
     * {@code "ENEM2025ENEM2025…"} (inclui o typo "ENEN") e os códigos de página tipo {@code *020125AM4*}.
     */
    private String stripWatermark(String text) {
        if (text == null) return "";
        String t = text;
        // Marca d'água "ENEM2025" repetida e fragmentos mangled da extração (ENEM20E4, ENEN2, ...).
        t = t.replaceAll("(?i)(ene[mn][ \\t]*\\d{4}[ \\t]*){2,}", " ");
        t = t.replaceAll("(?i)ene[mn][0-9oe]{1,4}", " ");
        // Rodapé do caderno: ÁREA em CAIXA ALTA (+ "E SUAS TECNOLOGIAS"), com nº de página opcional.
        // A caixa alta distingue o rodapé do texto corrido do enunciado (que usa minúsculas).
        t = t.replaceAll(
            "(?:\\d+\\s+)?(CI[ÊE]NCIAS HUMANAS|CI[ÊE]NCIAS DA NATUREZA|LINGUAGENS[, ]+C[ÓO]DIGOS|MATEM[ÁA]TICA)"
                + "( E SUAS TECNOLOGIAS)?( E)?", " ");
        // "SUAS TECNOLOGIAS" solto (quando o nome da área caiu na outra coluna), em CAIXA ALTA.
        t = t.replaceAll("(?:E )?SUAS TECNOLOGIAS", " ");
        // Caderno / dia / código de página.
        t = t.replaceAll("(?i)CADERNO\\s*\\d+|\\b\\dº?\\s*DIA\\b|\\*[0-9A-Za-z]{3,}\\*", " ");
        // Cor do caderno em CAIXA ALTA (+ nº de página) — só maiúsculas, para não pegar "azul" no texto.
        t = t.replaceAll("\\b(AZUL|AMARELO|BRANCO|ROSA|VERDE|CINZA|LARANJA)\\b(\\s+\\d{1,3})?", " ");
        // Glifos decorativos do rodapé: bullet (U+2022) e caractere de substituição (U+FFFD).
        t = t.replaceAll("[\\u2022\\uFFFD]+", " ");
        t = t.replaceAll("[ \\t]{2,}", " ");                            // espaços colapsados
        return t;
    }

    // ── Segmentação do texto em questões ────────────────────────────────────────

    private List<ImportExamRequest.Question> segment(String text, List<String> warnings) {
        List<ImportExamRequest.Question> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;

        String[] lines = text.split("\r?\n");

        // Índices das linhas que iniciam uma questão + o número capturado.
        List<Integer> starts = new ArrayList<>();
        List<Integer> numbers = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            Matcher m = QUESTION_START.matcher(lines[i]);
            if (m.find()) {
                starts.add(i);
                numbers.add(Integer.parseInt(m.group(1)));
            }
        }
        if (starts.isEmpty()) return out;

        for (int b = 0; b < starts.size(); b++) {
            int from = starts.get(b) + 1; // pula a própria linha "QUESTÃO N"
            int to = (b + 1 < starts.size()) ? starts.get(b + 1) : lines.length;
            int numero = numbers.get(b);
            out.add(parseBlock(lines, from, to, numero, warnings));
        }
        return out;
    }

    private ImportExamRequest.Question parseBlock(String[] lines, int from, int to,
                                                  int numero, List<String> warnings) {
        int[] markers = findMarkers(lines, from, to);
        int found = markers.length;

        String statement;
        List<ImportExamRequest.Answer> answers = new ArrayList<>();

        if (found < 2) {
            // Sem alternativas confiáveis: tudo vira enunciado, para o admin ajustar.
            statement = joinLines(lines, from, to);
            warnings.add("Questão " + numero
                + ": não foi possível detectar as alternativas automaticamente — revise na tela de revisão.");
        } else {
            statement = joinLines(lines, from, markers[0]);
            for (int k = 0; k < found; k++) {
                int altFrom = markers[k];
                int altTo = (k + 1 < found) ? markers[k + 1] : to;
                answers.add(buildAnswer((char) ('A' + k), lines, altFrom, altTo));
            }
            if (found != 5) {
                warnings.add("Questão " + numero + ": " + found
                    + " alternativa(s) detectada(s) (esperado 5) — confira na revisão.");
            }
        }

        if (statement.isBlank()) {
            warnings.add("Questão " + numero + ": enunciado vazio após a extração.");
        } else if (FORMULA_HINT.matcher(statement).find()) {
            warnings.add("Questão " + numero
                + ": pode conter fórmula/símbolo — revise e converta para |math| se necessário.");
        }

        // questionCode "Q{numero}" carrega o número real da questão no PDF → os avisos do persist
        // referenciam o mesmo número (ver AdminProvaService.questionRef).
        // language/type/difficulty/subject ficam nulos → normalizados no persist (pt_br/single/MEDIUM).
        return new ImportExamRequest.Question(
            "Q" + numero, null, null, null, null, null, null, null, statement, answers);
    }

    /**
     * Índices dos marcadores de alternativa. Prefere o <b>último</b> conjunto completo A–E (as
     * alternativas ficam no fim do bloco): assim um enunciado que começa com a palavra "A" ("A
     * quantidade de CO₂…") não é confundido com a alternativa A. Sem um conjunto completo, cai no
     * modo progressivo (primeiro A, depois B…) para aproveitar detecções parciais.
     */
    private int[] findMarkers(String[] lines, int from, int to) {
        int[] full = lastFullRun(lines, from, to);
        if (full != null) return full;

        int[] markers = new int[5];
        int found = 0;
        int search = from;
        for (int letter = 0; letter < 5; letter++) {
            int idx = findMarker(lines, search, to, (char) ('A' + letter));
            if (idx < 0) break;
            markers[found++] = idx;
            search = idx + 1;
        }
        return Arrays.copyOf(markers, found);
    }

    /** Último conjunto A&lt;B&lt;C&lt;D&lt;E do bloco (ancorado no último E, recuando). Null se incompleto. */
    private int[] lastFullRun(String[] lines, int from, int to) {
        int e = lastMarker(lines, from, to, 'E');
        if (e < 0) return null;
        int d = lastMarker(lines, from, e, 'D');
        if (d < 0) return null;
        int c = lastMarker(lines, from, d, 'C');
        if (c < 0) return null;
        int b = lastMarker(lines, from, c, 'B');
        if (b < 0) return null;
        int a = lastMarker(lines, from, b, 'A');
        if (a < 0) return null;
        return new int[]{a, b, c, d, e};
    }

    /** Primeira linha em [from, to) cujo marcador de alternativa case com {@code expected}. */
    private int findMarker(String[] lines, int from, int to, char expected) {
        for (int i = from; i < to; i++) {
            Matcher m = ALT_MARKER.matcher(lines[i]);
            if (m.find() && Character.toUpperCase(m.group(1).charAt(0)) == expected) {
                return i;
            }
        }
        return -1;
    }

    /** Última linha em [from, to) cujo marcador de alternativa case com {@code expected}. */
    private int lastMarker(String[] lines, int from, int to, char expected) {
        for (int i = to - 1; i >= from; i--) {
            Matcher m = ALT_MARKER.matcher(lines[i]);
            if (m.find() && Character.toUpperCase(m.group(1).charAt(0)) == expected) {
                return i;
            }
        }
        return -1;
    }

    private ImportExamRequest.Answer buildAnswer(char label, String[] lines, int altFrom, int altTo) {
        Matcher m = ALT_MARKER.matcher(lines[altFrom]);
        StringBuilder sb = new StringBuilder();
        if (m.find()) sb.append(m.group(2).trim());
        for (int i = altFrom + 1; i < altTo; i++) {
            String l = lines[i].trim();
            if (!l.isEmpty()) sb.append(' ').append(l);
        }
        // correct = null: o gabarito não vem do PDF da prova; o admin marca na revisão.
        return new ImportExamRequest.Answer(String.valueOf(label), sb.toString().trim(), null, null);
    }

    private String joinLines(String[] lines, int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to; i++) {
            String l = lines[i].strip();
            if (l.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(l);
        }
        return sb.toString();
    }

    // ── Extração de imagens (best-effort) ───────────────────────────────────────

    private List<ExtractedImage> extractImages(PDDocument doc, String slug, List<String> warnings) {
        List<ExtractedImage> out = new ArrayList<>();
        Set<String> seenHashes = new HashSet<>();
        int seq = 0;
        try {
            for (PDPage page : doc.getPages()) {
                PDResources res = page.getResources();
                if (res == null) continue;
                for (COSName name : res.getXObjectNames()) {
                    if (out.size() >= MAX_IMAGES) break;
                    try {
                        PDXObject xobj = res.getXObject(name);
                        if (!(xobj instanceof PDImageXObject img)) continue;
                        BufferedImage bi = img.getImage();
                        if (bi == null) continue;
                        if (bi.getWidth() < MIN_IMAGE_SIDE && bi.getHeight() < MIN_IMAGE_SIDE) continue;

                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        ImageIO.write(bi, "png", baos);
                        byte[] png = baos.toByteArray();

                        String hash = sha256(png);
                        if (hash != null && !seenHashes.add(hash)) continue; // dedup (logos repetidos)

                        seq++;
                        out.add(new ExtractedImage(slug + "_img" + seq + ".png", png, "image/png"));
                    } catch (Exception perImage) {
                        log.debug("event=pdf_image_skip name={} error={}", name.getName(), perImage.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("event=pdf_image_extract_failed error={}", e.getMessage());
        }

        if (!out.isEmpty()) {
            warnings.add(out.size() + " imagem(ns) extraída(s) do PDF (prefixo \"" + slug
                + "_img\") — associe cada uma à questão via |img|nome|/img| na revisão.");
        }
        return out;
    }

    // ── Utilidades ──────────────────────────────────────────────────────────────

    private String slug(String name) {
        if (name == null || name.isBlank()) return "prova";
        String s = name.trim().toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "_")
            .replaceAll("^_+|_+$", "");
        return s.isBlank() ? "prova" : s;
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception e) {
            return null;
        }
    }
}
