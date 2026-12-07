package com.platform.modules.admin.pdf;

import com.platform.modules.admin.dto.ImportExamRequest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class PdfExamExtractorTest {

    private final PdfExamExtractor extractor = new PdfExamExtractor();

    /** Duas questões diagramadas lado a lado, na MESMA faixa de "y" (como no ENEM). */
    private static final String[] LEFT = {
        "QUESTÃO 01", "Qual e a capital da Franca?",
        "A Lisboa", "B Paris", "C Madri", "D Roma", "E Berlim"
    };
    private static final String[] RIGHT = {
        "QUESTÃO 02", "Quanto e dois mais dois?",
        "A tres", "B quatro", "C cinco", "D seis", "E sete"
    };

    @Test
    void extractsTwoColumnPageAsSeparateQuestionsInLeftThenRightOrder() throws IOException {
        PdfExtractionResult result = extractor.extract(twoColumnPdf(), "prova");

        assertThat(result.request().questions()).hasSize(2);

        // Coluna esquerda vem primeiro, sem se misturar com a direita.
        ImportExamRequest.Question q1 = result.request().questions().get(0);
        assertThat(q1.questionCode()).isEqualTo("Q1");
        assertThat(q1.statement()).contains("capital").doesNotContain("dois mais dois");
        assertThat(q1.answers()).extracting(ImportExamRequest.Answer::label)
            .containsExactly("A", "B", "C", "D", "E");
        assertThat(q1.answers().get(1).text()).isEqualTo("Paris");

        // Coluna direita vem depois, íntegra.
        ImportExamRequest.Question q2 = result.request().questions().get(1);
        assertThat(q2.questionCode()).isEqualTo("Q2");
        assertThat(q2.statement()).contains("dois mais dois").doesNotContain("capital");
        assertThat(q2.answers().get(0).text()).isEqualTo("tres");
    }

    @Test
    void statementStartingWithLetterAIsNotMistakenForAlternative() throws IOException {
        // Enunciado começa com a palavra "A" — não pode virar a alternativa A.
        MultipartFile pdf = singleBlockPdf(
            "QUESTÃO 01",
            "A quantidade de CO2 subiu.",
            "Qual acao reduz o gas?",
            "A Plantar arvores",
            "B Instalar usinas",
            "C Energia solar",
            "D Manter fosseis",
            "E Menos residuos");

        PdfExtractionResult r = extractor.extract(pdf, "prova");

        assertThat(r.request().questions()).hasSize(1);
        ImportExamRequest.Question q = r.request().questions().get(0);
        // O enunciado inteiro (com o "A quantidade..." e a pergunta) fica no statement.
        assertThat(q.statement()).contains("quantidade de CO2").contains("Qual acao");
        // As 5 alternativas reais, com A = "Plantar..." (não o enunciado).
        assertThat(q.answers()).hasSize(5);
        assertThat(q.answers().get(0).text()).isEqualTo("Plantar arvores");
        assertThat(q.answers().get(4).text()).isEqualTo("Menos residuos");
    }

    @Test
    void watermarkIsStrippedFromExtractedText() throws IOException {
        MultipartFile pdf = singleBlockPdf(
            "QUESTÃO 01",
            "Enunciado curto.",
            "A resposta ENEM2025ENEM2025",
            "B outra",
            "C mais",
            "D quase",
            "E fim");

        PdfExtractionResult r = extractor.extract(pdf, "prova");

        ImportExamRequest.Question q = r.request().questions().get(0);
        assertThat(q.answers().get(0).text()).doesNotContain("ENEM2025");
        assertThat(q.answers().get(0).text()).contains("resposta");
    }

    @Test
    void noQuestionMarkersYieldNoQuestions() throws IOException {
        MultipartFile pdf = singleBlockPdf("Comunicado aos candidatos.", "Leia as instrucoes.");
        PdfExtractionResult result = extractor.extract(pdf, "aviso");
        assertThat(result.request().questions()).isEmpty();
    }

    // ── Geração de PDFs de teste ────────────────────────────────────────────────

    private MultipartFile twoColumnPdf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4); // largura ~595 → meio ~297
            doc.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            writeColumn(doc, page, font, 50, 780, LEFT);   // coluna esquerda
            writeColumn(doc, page, font, 340, 780, RIGHT); // coluna direita (mesmo y)
            return toMultipart(doc, "prova2col.pdf");
        }
    }

    private MultipartFile singleBlockPdf(String... lines) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            writeColumn(doc, page, font, 50, 760, lines);
            return toMultipart(doc, "aviso.pdf");
        }
    }

    private void writeColumn(PDDocument doc, PDPage page, PDType1Font font,
                             float x, float y, String[] lines) throws IOException {
        try (PDPageContentStream cs = new PDPageContentStream(
                doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            cs.beginText();
            cs.setFont(font, 11);
            cs.setLeading(15);
            cs.newLineAtOffset(x, y);
            for (String l : lines) {
                cs.showText(l);
                cs.newLine();
            }
            cs.endText();
        }
    }

    private MultipartFile toMultipart(PDDocument doc, String name) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.save(baos);
        return new MockMultipartFile("file", name, "application/pdf", baos.toByteArray());
    }
}
