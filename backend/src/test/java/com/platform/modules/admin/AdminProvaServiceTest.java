package com.platform.modules.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.modules.admin.dto.AddImagesResponse;
import com.platform.modules.admin.dto.ProvaUploadResponse;
import com.platform.modules.admin.entity.ProvaUpload;
import com.platform.modules.admin.entity.QuestionAsset;
import com.platform.modules.admin.pdf.GabaritoPdfParser;
import com.platform.modules.admin.pdf.PdfExamExtractor;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionOptionRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.admin.repository.ProvaUploadRepository;
import com.platform.modules.admin.repository.QuestionAssetRepository;
import com.platform.modules.storage.R2StorageService;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminProvaServiceTest {

    @Mock ExamRepository examRepository;
    @Mock QuestionRepository questionRepository;
    @Mock QuestionOptionRepository questionOptionRepository;
    @Mock ProvaUploadRepository uploadRepository;
    @Mock QuestionAssetRepository questionAssetRepository;
    @Mock ExamAttemptRepository examAttemptRepository;
    @Mock RoletaSessionAnswerRepository roletaSessionAnswerRepository;
    @Mock R2StorageService r2;
    @Mock PdfExamExtractor pdfExtractor;
    @Mock GabaritoPdfParser gabaritoParser;
    @Mock ImportProgressRegistry importProgress;

    @InjectMocks AdminProvaService service;

    /** Serviço com ObjectMapper, PdfExamExtractor e GabaritoPdfParser reais (o @InjectMocks só injeta os @Mock). */
    private AdminProvaService svc() {
        return new AdminProvaService(new ObjectMapper(), examRepository,
            questionRepository, questionOptionRepository, uploadRepository,
            questionAssetRepository, examAttemptRepository, roletaSessionAnswerRepository,
            r2, new PdfExamExtractor(), new GabaritoPdfParser(), new ImportProgressRegistry());
    }

    private MultipartFile jsonFile(String content) {
        return new MockMultipartFile("file", "enem.json", "application/json",
            content.getBytes(StandardCharsets.UTF_8));
    }

    /** PNG válido (magic bytes 89 50 4E 47) com o nome dado. */
    private MultipartFile pngImage(String name) {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        return new MockMultipartFile("images", name, "image/png", png);
    }

    private static final String ENEM_JSON = """
        {
          "exam": {
            "examCode": "ENEM_2025", "name": "ENEM 2025 — Dia 1", "year": 2025,
            "examType": "Regular", "examDay": 1, "durationMinutes": 330,
            "tags": ["ENEM", "Linguagens"]
          },
          "questions": [
            { "questionCode": "ENEM_2025_REG_D1_01_ING", "coItem": "123456", "language": "en",
              "questionType": "single", "difficulty": "MEDIUM",
              "subject": "Linguagens", "optionText": "ingles", "tags": ["linguagens"],
              "statement": "|img|ENEM_2025_REG_D1_01_ING.jpg|/img| texto",
              "answers": [
                { "label": "A", "text": "errada", "correct": false },
                { "label": "B", "text": "certa", "correct": true },
                { "label": "C", "text": "errada", "correct": false }
              ] }
          ]
        }
        """;

    // ── Happy path ──────────────────────────────────────────────────────────────

    @Test
    void uploadTransformsRealJsonIntoExamTagsQuestionsAnswers() {
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);

        ProvaUploadResponse resp = svc().upload(jsonFile(ENEM_JSON), null, "admin@x.com");

        assertThat(resp.provaId()).isNotNull();
        assertThat(resp.status()).isEqualTo("DRAFT");
        assertThat(resp.questoesDetectadas()).isEqualTo(1);
        assertThat(resp.avisos()).isEmpty();

        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        Exam exam = examCap.getValue();
        assertThat(exam.getExamCode()).isEqualTo("ENEM_2025"); // sem colisão → código canônico
        assertThat(exam.getName()).isEqualTo("ENEM 2025 — Dia 1");
        assertThat(exam.getExamType()).isEqualTo("Regular");
        assertThat(exam.getYear()).isEqualTo(2025);
        assertThat(exam.getExamDay()).isEqualTo(1);
        assertThat(exam.getDuration()).isEqualTo(330);
        assertThat(exam.getStatus()).isEqualTo("DRAFT");
        assertThat(exam.getTags()).containsExactlyInAnyOrder("ENEM", "Linguagens");

        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository).save(qCap.capture());
        Question q = qCap.getValue();
        assertThat(q.getQuestionCode()).isEqualTo("ENEM_2025_REG_D1_01_ING");
        assertThat(q.getSourceQuestionCode()).isEqualTo("ENEM_2025_REG_D1_01_ING"); // código original preservado
        assertThat(q.getCoItem()).isEqualTo("123456"); // CO_ITEM do JSON, sem sobrescrever o código
        assertThat(q.getLanguage()).isEqualTo("en");
        assertThat(q.getQuestionType()).isEqualTo("single");
        assertThat(q.getOptionText()).isEqualTo("ingles");
        assertThat(q.getDifficulty()).isEqualTo("MEDIUM");
        assertThat(q.getSubject()).isEqualTo("Linguagens");
        assertThat(q.getTags()).containsExactly("linguagens");
        assertThat(q.getStatement()).contains("|img|ENEM_2025_REG_D1_01_ING.jpg|/img|");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> optCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository).saveAll(optCap.capture());
        List<QuestionOption> opts = optCap.getValue();
        assertThat(opts).hasSize(3);
        assertThat(opts.get(1).isCorrect()).isTrue();
        assertThat(opts.get(1).getLabel()).isEqualTo("B");
        assertThat(opts.get(1).getStatement()).isEqualTo("certa");
        assertThat(opts.get(0).isCorrect()).isFalse();
    }

    @Test
    void uploadAutoEnablesLanguageSelectionWhenBothLanguagesPresent() {
        // JSON sem hasLanguageSelection, mas com questão de inglês E de espanhol → auto-liga.
        String json = """
            {
              "exam": { "examCode": "ENEM_2025", "name": "ENEM 2025 — Dia 1", "year": 2025,
                        "examType": "ENEM", "examDay": 1, "durationMinutes": 330, "tags": ["ENEM"] },
              "questions": [
                { "questionCode": "ENEM_2025_REG_D1_01_ING", "optionText": "ingles", "difficulty": "MEDIUM",
                  "subject": "Linguagens", "statement": "en",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] },
                { "questionCode": "ENEM_2025_REG_D1_01_ESP", "optionText": "espanhol", "difficulty": "MEDIUM",
                  "subject": "Linguagens", "statement": "es",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] },
                { "questionCode": "ENEM_2025_REG_D1_06", "difficulty": "MEDIUM",
                  "subject": "Linguagens", "statement": "neutra",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] }
              ]
            }
            """;
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);

        ProvaUploadResponse resp = svc().upload(jsonFile(json), null, "admin@x.com");

        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().isHasLanguageSelection()).isTrue();
        assertThat(resp.avisos()).anyMatch(a -> a.contains("língua estrangeira ativada automaticamente"));
    }

    @Test
    void uploadKeepsLanguageSelectionOffWhenOnlyOneLanguage() {
        // ENEM_JSON tem só inglês (nenhum espanhol) → não liga sozinho.
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);

        svc().upload(jsonFile(ENEM_JSON), null, "admin@x.com");

        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().isHasLanguageSelection()).isFalse();
    }

    @Test
    void uploadSetsPositionByImportOrder_notByQuestionCode() {
        // Códigos fora de ordem (999, 111, 555) → position segue a ORDEM DO ARRAY (prova), não o código.
        String json = """
            {
              "exam": { "examCode": "ENEM_2025", "name": "P", "year": 2025, "examType": "ENEM",
                        "examDay": 1, "durationMinutes": 330, "tags": [] },
              "questions": [
                { "questionCode": "999", "difficulty": "MEDIUM", "subject": "X", "statement": "a",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] },
                { "questionCode": "111", "difficulty": "MEDIUM", "subject": "X", "statement": "b",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] },
                { "questionCode": "555", "difficulty": "MEDIUM", "subject": "X", "statement": "c",
                  "answers": [ { "label": "A", "text": "x", "correct": true } ] }
              ]
            }
            """;
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);

        svc().upload(jsonFile(json), null, "admin@x.com");

        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository, times(3)).save(qCap.capture());
        List<Question> saved = qCap.getAllValues();
        // ordem do array: 999 (pos 1), 111 (pos 2), 555 (pos 3) — não a ordem do código
        assertThat(saved).extracting(Question::getQuestionCode).containsExactly("999", "111", "555");
        assertThat(saved).extracting(Question::getPosition).containsExactly(1, 2, 3);
    }

    // ── Imagens (R2) ────────────────────────────────────────────────────────────

    @Test
    void uploadStoresImagesToR2AndRecordsAsset() {
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);
        when(questionAssetRepository.findByStorageKey(anyString())).thenReturn(Optional.empty());

        ProvaUploadResponse resp = svc().upload(
            jsonFile(ENEM_JSON),
            List.of(pngImage("ENEM_2025_REG_D1_01_ING.jpg")),
            "admin@x.com");

        assertThat(resp.imagensDetectadas()).isEqualTo(1);
        verify(r2).put(eq("questions/ENEM_2025_REG_D1_01_ING.jpg"), any(), eq("image/png"));

        ArgumentCaptor<QuestionAsset> assetCap = ArgumentCaptor.forClass(QuestionAsset.class);
        verify(questionAssetRepository).save(assetCap.capture());
        assertThat(assetCap.getValue().getStorageKey()).isEqualTo("questions/ENEM_2025_REG_D1_01_ING.jpg");
        assertThat(assetCap.getValue().getContentType()).isEqualTo("image/png");
        assertThat(assetCap.getValue().getSha256()).isNotBlank();
    }

    @Test
    void uploadSkipsNonImageFileWithWarning() {
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(false);
        MultipartFile bogus = new MockMultipartFile("images", "fake.jpg", "image/jpeg",
            "isto não é imagem".getBytes(StandardCharsets.UTF_8));

        ProvaUploadResponse resp = svc().upload(jsonFile(ENEM_JSON), List.of(bogus), "admin@x.com");

        assertThat(resp.imagensDetectadas()).isZero();
        assertThat(resp.avisos()).anyMatch(a -> a.contains("não é JPEG/PNG/WebP"));
        verify(r2, never()).put(anyString(), any(), anyString());
    }

    @Test
    void addImagesStoresAndReturnsCount() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(uploadRepository.findByExamId(provaId)).thenReturn(List.of());
        when(questionAssetRepository.findByStorageKey(anyString())).thenReturn(Optional.empty());

        AddImagesResponse resp = service.addImages(provaId, List.of(pngImage("Q1.png")));

        assertThat(resp.stored()).isEqualTo(1);
        verify(r2).put(eq("questions/Q1.png"), any(), eq("image/png"));
        verify(questionAssetRepository).save(any(QuestionAsset.class));
    }

    @Test
    void addImagesRejectsWhenEmpty() {
        UUID provaId = UUID.randomUUID();
        when(examRepository.findById(provaId)).thenReturn(Optional.of(new Exam()));
        assertThatThrownBy(() -> service.addImages(provaId, List.of()))
            .isInstanceOf(BusinessException.class).hasMessageContaining("ao menos uma imagem");
    }

    @Test
    void deleteProvaAlsoRemovesR2Objects() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(questionRepository.findByExamIdOrdered(provaId)).thenReturn(List.of());

        ProvaUpload up = new ProvaUpload();
        UUID uploadId = UUID.randomUUID();
        up.setUploadId(uploadId);
        when(uploadRepository.findByExamId(provaId)).thenReturn(List.of(up));

        QuestionAsset asset = new QuestionAsset();
        asset.setStorageKey("questions/Q1.png");
        when(questionAssetRepository.findByProvaUploadId(uploadId)).thenReturn(List.of(asset));

        service.deleteProva(provaId);

        // Limpa os filhos que travam a exclusão (tentativas + respostas da roleta), depois R2 + exam.
        verify(examAttemptRepository).deleteByExamId(provaId);
        verify(roletaSessionAnswerRepository).deleteByExamId(provaId);
        verify(r2).deleteKeys(List.of("questions/Q1.png"));
        verify(questionAssetRepository).deleteAll(List.of(asset));
        verify(examRepository).delete(exam);
    }

    // ── Colisão de código: 409 (sem replace) ou substituição (replace) ─────────

    @Test
    void uploadWithExistingCodeThrows409WhenNotReplace() {
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(true);

        assertThatThrownBy(() -> svc().upload(jsonFile(ENEM_JSON), null, "admin@x.com"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Já existe uma prova");

        verify(examRepository, never()).save(any()); // não cria cópia com sufixo
    }

    @Test
    void uploadWithReplaceDeletesExistingAndImportsCleanCode() {
        UUID oldId = UUID.randomUUID();
        Exam old = new Exam();
        old.setExamId(oldId);
        old.setExamCode("ENEM_2025");
        when(examRepository.existsByExamCode("ENEM_2025")).thenReturn(true);
        when(examRepository.findByExamCode("ENEM_2025")).thenReturn(Optional.of(old));
        when(examRepository.findById(oldId)).thenReturn(Optional.of(old));
        when(questionRepository.findByExamIdOrdered(oldId)).thenReturn(List.of());
        when(uploadRepository.findByExamId(oldId)).thenReturn(List.of());

        // replace = true (assinatura de 6 args).
        ProvaUploadResponse resp = svc().upload(jsonFile(ENEM_JSON), null, null, true, "admin@x.com", null);

        // A versão anterior foi apagada (tentativas + roleta + exam)…
        verify(examAttemptRepository).deleteByExamId(oldId);
        verify(roletaSessionAnswerRepository).deleteByExamId(oldId);
        verify(examRepository).delete(old);
        assertThat(resp.avisos()).anyMatch(a -> a.contains("substituída"));

        // …e a nova entrou com o código LIMPO (sem sufixo) — essencial pro casamento TRI por CO_ITEM.
        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().getExamCode()).isEqualTo("ENEM_2025");

        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository).save(qCap.capture());
        assertThat(qCap.getValue().getQuestionCode()).isEqualTo("ENEM_2025_REG_D1_01_ING");
    }

    // ── Avisos ────────────────────────────────────────────────────────────────

    @Test
    void uploadWarnsWhenNoCorrectAnswer() {
        when(examRepository.existsByExamCode(anyString())).thenReturn(false);
        String json = """
            { "exam": { "examCode": "X", "name": "P" },
              "questions": [ { "questionCode": "X1", "difficulty": "HARD", "statement": "?",
                "answers": [ { "label": "A", "text": "a", "correct": false } ] } ] }
            """;

        ProvaUploadResponse resp = svc().upload(jsonFile(json), null, "admin@x.com");

        assertThat(resp.avisos()).anyMatch(a -> a.contains("nenhuma alternativa"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> optCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository).saveAll(optCap.capture());
        assertThat(optCap.getValue()).noneMatch(QuestionOption::isCorrect);
    }

    // ── PDF (LeitorPdf — extração mecânica) ──────────────────────────────────────

    /** Gera um PDF de uma página com as linhas dadas (para exercitar a extração real). */
    private MultipartFile pdfFile(String name, String... lines) {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.setLeading(16);
                cs.newLineAtOffset(50, 780);
                for (String line : lines) {
                    cs.showText(line);
                    cs.newLine();
                }
                cs.endText();
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            return new MockMultipartFile("file", name, "application/pdf", baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void uploadPdfExtractsQuestionsIntoDraft() {
        MultipartFile pdf = pdfFile("fuvest.pdf",
            "QUESTÃO 01",
            "Qual e a capital da Franca?",
            "A Lisboa",
            "B Paris",
            "C Madri",
            "D Roma",
            "E Berlim",
            "QUESTÃO 02",
            "Quanto e 2 + 2?",
            "A 3",
            "B 4",
            "C 5",
            "D 6",
            "E 7");

        ProvaUploadResponse resp = svc().upload(pdf, null, "admin@x.com");

        assertThat(resp.status()).isEqualTo("DRAFT");
        assertThat(resp.provaId()).isNotNull();
        assertThat(resp.questoesDetectadas()).isEqualTo(2);
        assertThat(resp.avisos()).anyMatch(a -> a.contains("Rascunho gerado automaticamente"));
        assertThat(resp.avisos()).anyMatch(a -> a.contains("marque o gabarito"));
        // Gabarito não vem do PDF → toda questão sem alternativa correta gera aviso.
        assertThat(resp.avisos()).anyMatch(a -> a.contains("nenhuma alternativa"));

        // Prova criada em DRAFT com fileType "pdf".
        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().getStatus()).isEqualTo("DRAFT");

        // Duas questões, cada uma com 5 alternativas A–E e nenhuma marcada como correta.
        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository, times(2)).save(qCap.capture());
        assertThat(qCap.getAllValues().get(0).getStatement()).contains("capital");
        assertThat(qCap.getAllValues().get(1).getStatement()).contains("2 + 2");

        // Código namespaced pelo exam_code (único) → não colide com outra importação (Q91 etc.).
        String examCode = examCap.getValue().getExamCode();
        assertThat(qCap.getAllValues().get(0).getQuestionCode()).isEqualTo(examCode + "-Q1");
        assertThat(qCap.getAllValues().get(1).getQuestionCode()).isEqualTo(examCode + "-Q2");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> optCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository, times(2)).saveAll(optCap.capture());
        List<QuestionOption> firstQuestion = optCap.getAllValues().get(0);
        assertThat(firstQuestion).hasSize(5);
        assertThat(firstQuestion).extracting(QuestionOption::getLabel)
            .containsExactly("A", "B", "C", "D", "E");
        assertThat(firstQuestion.get(1).getStatement()).isEqualTo("Paris");
        assertThat(firstQuestion).noneMatch(QuestionOption::isCorrect);
    }

    @Test
    void uploadPdfWithGabaritoMarksCorrectAnswers() {
        MultipartFile prova = pdfFile("enem_2025_d1.pdf",
            "QUESTÃO 01", "Qual e a capital da Franca?",
            "A Lisboa", "B Paris", "C Madri", "D Roma", "E Berlim",
            "QUESTÃO 02", "Quanto e 2 + 2?",
            "A 3", "B 4", "C 5", "D 6", "E 7");
        // Gabarito: questão 1 → B, questão 2 → D.
        MultipartFile gabarito = pdfFile("gabarito.pdf", "QUESTAO GABARITO", "1 B", "2 D");

        ProvaUploadResponse resp = svc().upload(prova, null, gabarito, "admin@x.com", null);

        assertThat(resp.status()).isEqualTo("DRAFT");
        assertThat(resp.avisos()).anyMatch(a -> a.contains("Gabarito:"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> optCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository, times(2)).saveAll(optCap.capture());

        // Questão 1: só a alternativa B correta.
        assertThat(optCap.getAllValues().get(0)).filteredOn(QuestionOption::isCorrect)
            .extracting(QuestionOption::getLabel).containsExactly("B");
        // Questão 2: só a alternativa D correta.
        assertThat(optCap.getAllValues().get(1)).filteredOn(QuestionOption::isCorrect)
            .extracting(QuestionOption::getLabel).containsExactly("D");

        // Área/disciplina inferida por faixa (1–45 = Linguagens) e origem ENEM 2025.
        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository, times(2)).save(qCap.capture());
        assertThat(qCap.getAllValues().get(0).getSubject()).contains("Linguagens");
        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().getExamType()).isEqualTo("ENEM");
        assertThat(examCap.getValue().getYear()).isEqualTo(2025);
    }

    @Test
    void uploadDia1PdfMarksLanguageAndAppliesGabaritoPerLanguage() {
        // Mesma questão 01 em inglês (1ª) e espanhol (2ª) — convenção do caderno INEP.
        MultipartFile prova = pdfFile("enem_2024_d1.pdf",
            "QUESTÃO 01", "English statement",
            "A alt ai", "B alt bi", "C alt ci", "D alt di", "E alt ei",
            "QUESTÃO 01", "Enunciado espanhol",
            "A alt ae", "B alt be", "C alt ce", "D alt de", "E alt ee");
        // Gabarito: Q1 inglês = A, espanhol = D.
        MultipartFile gabarito = pdfFile("gab.pdf", "INGLES ESPANHOL", "1 A D");

        ProvaUploadResponse resp = svc().upload(prova, null, gabarito, "admin@x.com", null);

        assertThat(resp.avisos()).anyMatch(a -> a.contains("língua estrangeira"));

        // Seleção de idioma ativada na prova.
        ArgumentCaptor<Exam> examCap = ArgumentCaptor.forClass(Exam.class);
        verify(examRepository).save(examCap.capture());
        assertThat(examCap.getValue().isHasLanguageSelection()).isTrue();

        // 1ª questão marcada como inglês, 2ª como espanhol.
        ArgumentCaptor<Question> qCap = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository, times(2)).save(qCap.capture());
        assertThat(qCap.getAllValues().get(0).getOptionText()).isEqualTo("ingles");
        assertThat(qCap.getAllValues().get(1).getOptionText()).isEqualTo("espanhol");

        // Gabarito por língua: inglês → A, espanhol → D.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> optCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository, times(2)).saveAll(optCap.capture());
        assertThat(optCap.getAllValues().get(0)).filteredOn(QuestionOption::isCorrect)
            .extracting(QuestionOption::getLabel).containsExactly("A");
        assertThat(optCap.getAllValues().get(1)).filteredOn(QuestionOption::isCorrect)
            .extracting(QuestionOption::getLabel).containsExactly("D");
    }

    @Test
    void uploadPdfWithoutDetectableQuestionsFallsBackToReview() {
        MultipartFile pdf = pdfFile("aviso.pdf",
            "Comunicado aos candidatos.",
            "Leia as instrucoes antes de comecar.");

        ProvaUploadResponse resp = svc().upload(pdf, null, "admin@x.com");

        assertThat(resp.status()).isEqualTo("REVIEW_REQUIRED");
        assertThat(resp.provaId()).isNull();
        assertThat(resp.avisos()).anyMatch(a -> a.contains("Nenhuma questão foi detectada"));
        verify(examRepository, never()).save(any());
    }

    @Test
    void uploadInvalidPdfFallsBackToReview() {
        MultipartFile pdf = new MockMultipartFile("file", "fuvest.pdf", "application/pdf",
            "%PDF-1.4 corrompido".getBytes(StandardCharsets.UTF_8));

        ProvaUploadResponse resp = svc().upload(pdf, null, "admin@x.com");

        assertThat(resp.provaId()).isNull();
        assertThat(resp.status()).isEqualTo("REVIEW_REQUIRED");
        verify(examRepository, never()).save(any());
        ArgumentCaptor<ProvaUpload> upCap = ArgumentCaptor.forClass(ProvaUpload.class);
        verify(uploadRepository).save(upCap.capture());
        assertThat(upCap.getValue().getFileType()).isEqualTo("pdf");
    }

    // ── Validações ──────────────────────────────────────────────────────────────

    @Test
    void uploadRejectsUnsupportedExtension() {
        MultipartFile txt = new MockMultipartFile("file", "p.txt", "text/plain",
            "x".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.upload(txt, null, "a"))
            .isInstanceOf(BusinessException.class).hasMessageContaining(".json");
        verifyNoInteractions(examRepository);
    }

    @Test
    void uploadRejectsEmptyQuestions() {
        String json = "{ \"exam\": { \"examCode\": \"X\", \"name\": \"P\" }, \"questions\": [] }";
        assertThatThrownBy(() -> svc().upload(jsonFile(json), null, "a"))
            .isInstanceOf(BusinessException.class).hasMessageContaining("Nenhuma questão");
    }

    @Test
    void uploadRejectsInvalidJson() {
        assertThatThrownBy(() -> svc().upload(jsonFile("{ não é json"), null, "a"))
            .isInstanceOf(BusinessException.class).hasMessageContaining("JSON inválido");
    }

    // ── Status ──────────────────────────────────────────────────────────────────

    @Test
    void updateStatusChangesExamAndSyncsUploads() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        exam.setStatus("DRAFT");
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        ProvaUpload up = new ProvaUpload();
        up.setStatus("DRAFT");
        when(uploadRepository.findByExamId(provaId)).thenReturn(List.of(up));

        service.updateStatus(provaId, "PUBLISHED");

        assertThat(exam.getStatus()).isEqualTo("PUBLISHED");
        verify(examRepository).save(exam);
        assertThat(up.getStatus()).isEqualTo("PUBLISHED");
        verify(uploadRepository).saveAll(any());
    }

    @Test
    void updateStatusThrowsWhenProvaNotFound() {
        UUID provaId = UUID.randomUUID();
        when(examRepository.findById(provaId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateStatus(provaId, "PUBLISHED"))
            .isInstanceOf(BusinessException.class);
    }

    // ── Detalhe / edição de questão ────────────────────────────────────────────

    @Test
    void getDetailReturnsExamAndQuestionsWithGabarito() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        exam.setExamCode("ENEM_2025");
        exam.setName("ENEM 2025");
        exam.setStatus("DRAFT");
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));

        Question q = new Question();
        q.setQuestionId(UUID.randomUUID());
        q.setExamId(provaId);
        q.setQuestionCode("Q1");
        q.setStatement("enunciado");
        q.setDifficulty("MEDIUM");
        QuestionOption opt = new QuestionOption();
        opt.setAnswerId(UUID.randomUUID());
        opt.setLabel("A");
        opt.setStatement("alt A");
        opt.setCorrect(true);
        opt.setPosition(0);
        q.setOptions(List.of(opt));
        when(questionRepository.findByExamIdWithOptions(provaId)).thenReturn(List.of(q));

        var detail = service.getDetail(provaId);

        assertThat(detail.provaId()).isEqualTo(provaId.toString());
        assertThat(detail.questions()).hasSize(1);
        assertThat(detail.questions().get(0).answers().get(0).correct()).isTrue();
    }

    @Test
    void updateQuestionReplacesAnswersAndKeepsFields() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        exam.setExamType("ENEM");
        exam.setYear(2023);
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        q.setQuestionCode("Q1");
        // Duas alternativas já existentes (com answer_id) que devem ser reaproveitadas, não recriadas.
        var existingA = optWithId(q, "A", 0);
        var existingB = optWithId(q, "B", 1);
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(questionOptionRepository.findByQuestionIdOrdered(qId))
            .thenReturn(List.of(existingA, existingB));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "novo enunciado", "HARD", "Física", "single",
            List.of(
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "errada", false, null),
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("B", "certa", true, "gabarito")
            ),
            List.of("mecanica", "  ", "cinematica"),
            "  observação interna  ",
            List.of(
                new com.platform.modules.admin.dto.MetaEntryDto("competencia", "C5"),
                new com.platform.modules.admin.dto.MetaEntryDto("", "ignorada"),
                new com.platform.modules.admin.dto.MetaEntryDto("competencia", "C6")
            ));

        var result = service.updateQuestion(provaId, qId, req);

        assertThat(q.getStatement()).isEqualTo("novo enunciado");
        assertThat(q.getDifficulty()).isEqualTo("HARD");
        assertThat(q.getSubject()).isEqualTo("Física");
        // Tags limpas (descarta em branco).
        assertThat(q.getTags()).containsExactlyInAnyOrder("mecanica", "cinematica");
        // Observação com trim.
        assertThat(q.getInternalNote()).isEqualTo("observação interna");
        // Metadata: chave em branco descartada; duplicada = last-wins.
        assertThat(q.getMetadata()).containsEntry("competencia", "C6").hasSize(1);
        // Edição in-place: NUNCA apaga as alternativas (senão quebraria a FK das respostas de alunos).
        verify(questionOptionRepository, never()).deleteByQuestionId(any());
        verify(questionOptionRepository).saveAll(any());
        assertThat(result.answers()).hasSize(2);
        assertThat(result.answers().get(1).correct()).isTrue();
        // Reaproveita os answer_id existentes (não recria com id novo).
        assertThat(result.answers().get(0).id()).isEqualTo(existingA.getAnswerId().toString());
        assertThat(result.answers().get(1).id()).isEqualTo(existingB.getAnswerId().toString());
        // O texto/gabarito das alternativas existentes foi atualizado no lugar.
        assertThat(existingB.getStatement()).isEqualTo("certa");
        assertThat(existingB.isCorrect()).isTrue();
        // DTO retornado carrega origem derivada e metadados.
        assertThat(result.origin()).isEqualTo("ENEM 2023");
        assertThat(result.examYear()).isEqualTo(2023);
        assertThat(result.tags()).containsExactlyInAnyOrder("mecanica", "cinematica");
        assertThat(result.internalNote()).isEqualTo("observação interna");
        assertThat(result.metadata()).extracting(com.platform.modules.admin.dto.MetaEntryDto::key).containsExactly("competencia");
    }

    /** Alternativa gerenciada com answer_id, usada para simular alternativas já persistidas. */
    private QuestionOption optWithId(Question q, String label, int position) {
        QuestionOption opt = new QuestionOption();
        opt.setAnswerId(UUID.randomUUID());
        opt.setQuestion(q);
        opt.setLabel(label);
        opt.setPosition(position);
        return opt;
    }

    @Test
    void updateQuestionReusesOptionsAndDeletesOnlyExtras() {
        // Cenário do bug em PROD: questão de prova publicada já respondida por aluno. Editar não pode
        // apagar as alternativas (FK ON DELETE RESTRICT), então elas são atualizadas in-place.
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        var e0 = optWithId(q, "A", 0);
        var e1 = optWithId(q, "B", 1);
        var e2 = optWithId(q, "C", 2); // esta sobra (o request manda só 2 alternativas)
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));
        when(questionOptionRepository.findByQuestionIdOrdered(qId)).thenReturn(List.of(e0, e1, e2));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "enunciado", "MEDIUM", "Mat", "single",
            List.of(
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "4", false, null),
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("B", "8", true, "gabarito")),
            null, null, null);

        var result = service.updateQuestion(provaId, qId, req);

        // Não apaga a questão inteira; reaproveita e0/e1 (answer_id preservado → FK dos alunos intacta).
        verify(questionOptionRepository, never()).deleteByQuestionId(any());
        assertThat(result.answers().get(0).id()).isEqualTo(e0.getAnswerId().toString());
        assertThat(result.answers().get(1).id()).isEqualTo(e1.getAnswerId().toString());
        // Só a alternativa excedente (C) é removida.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuestionOption>> delCap = ArgumentCaptor.forClass(List.class);
        verify(questionOptionRepository).deleteAll(delCap.capture());
        assertThat(delCap.getValue()).containsExactly(e2);
    }

    @Test
    void updateQuestionAllowsNoCorrectAnswer_annulledQuestion() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        var e0 = optWithId(q, "A", 0);
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));
        when(questionOptionRepository.findByQuestionIdOrdered(qId)).thenReturn(List.of(e0));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "x", "MEDIUM", "Mat", "single",
            List.of(new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "a", false, null)),
            null, null, null);

        var result = service.updateQuestion(provaId, qId, req);

        // Questão anulada: salva sem nenhuma alternativa correta.
        assertThat(result.answers()).hasSize(1);
        assertThat(result.answers().get(0).correct()).isFalse();
        verify(questionRepository).save(q);
    }

    @Test
    void updateQuestionRejectsWhenQuestionNotInThisProva() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(UUID.randomUUID()); // outra prova
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "x", "MEDIUM", "Mat", "single",
            List.of(new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "a", true, null)),
            null, null, null);

        assertThatThrownBy(() -> service.updateQuestion(provaId, qId, req))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void updateQuestionSingleRejectsMultipleCorrect() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "x", "MEDIUM", "Mat", "single",
            List.of(
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "a", true, null),
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("B", "b", true, null)),
            null, null, null);

        assertThatThrownBy(() -> service.updateQuestion(provaId, qId, req))
            .isInstanceOf(BusinessException.class).hasMessageContaining("única");
        verify(questionOptionRepository, never()).deleteByQuestionId(any());
    }

    @Test
    void updateQuestionMultipleAcceptsSeveralCorrect() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));

        var req = new com.platform.modules.admin.dto.UpdateQuestionRequest(
            "x", "MEDIUM", "Mat", "multiple",
            List.of(
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("A", "a", true, null),
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("B", "b", true, null),
                new com.platform.modules.admin.dto.UpdateQuestionRequest.AnswerInput("C", "c", false, null)),
            null, null, null);

        var result = service.updateQuestion(provaId, qId, req);

        assertThat(q.getQuestionType()).isEqualTo("multiple");
        assertThat(result.questionType()).isEqualTo("multiple");
        assertThat(result.answers().stream().filter(a -> a.correct()).count()).isEqualTo(2);
    }

    @Test
    void addQuestionCreatesBlankWithFiveOptions() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        exam.setExamCode("ADM-X");
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(questionRepository.countByExamId(provaId)).thenReturn(2L);

        var result = service.addQuestion(provaId);

        assertThat(result.answers()).hasSize(5);
        assertThat(result.questionType()).isEqualTo("single");
        assertThat(result.answers().stream().anyMatch(a -> a.correct())).isFalse();
        verify(questionRepository).save(any(Question.class));
        verify(questionOptionRepository).saveAll(any());
    }

    @Test
    void deleteQuestionRemovesOptionsAndQuestion() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(provaId);
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));

        service.deleteQuestion(provaId, qId);

        verify(questionOptionRepository).deleteByQuestionId(qId);
        verify(questionRepository).delete(q);
    }

    @Test
    void deleteQuestionRejectsWhenNotInThisProva() {
        UUID provaId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        Question q = new Question();
        q.setQuestionId(qId);
        q.setExamId(UUID.randomUUID());
        when(questionRepository.findById(qId)).thenReturn(Optional.of(q));

        assertThatThrownBy(() -> service.deleteQuestion(provaId, qId))
            .isInstanceOf(BusinessException.class);
        verify(questionRepository, never()).delete(any());
    }

    @Test
    void deleteProvaRemovesQuestionsUploadsAndExam() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        Question q = new Question();
        q.setQuestionId(UUID.randomUUID());
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(questionRepository.findByExamIdOrdered(provaId)).thenReturn(List.of(q));
        when(uploadRepository.findByExamId(provaId)).thenReturn(List.of());

        service.deleteProva(provaId);

        verify(questionOptionRepository).deleteByQuestionId(q.getQuestionId());
        verify(questionRepository).deleteAll(any());
        verify(examRepository).delete(exam);
    }

    @Test
    void updateMetadataUpdatesExamFields() {
        UUID provaId = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(provaId);
        when(examRepository.findById(provaId)).thenReturn(Optional.of(exam));
        when(uploadRepository.findByExamId(provaId)).thenReturn(List.of());

        service.updateMetadata(provaId, new com.platform.modules.admin.dto.UpdateProvaMetadataRequest(
            "Novo Nome", "ENEM", 2024, 1, 300, List.of("tag1", "tag2"), true));

        assertThat(exam.getName()).isEqualTo("Novo Nome");
        assertThat(exam.getExamType()).isEqualTo("ENEM");
        assertThat(exam.getYear()).isEqualTo(2024);
        assertThat(exam.getDuration()).isEqualTo(300);
        assertThat(exam.isHasLanguageSelection()).isTrue();
        assertThat(exam.getTags()).containsExactlyInAnyOrder("tag1", "tag2");
        verify(examRepository).save(exam);
    }

    @Test
    void listExamsMapsExamsWithQuestionCount() {
        UUID id = UUID.randomUUID();
        Exam exam = new Exam();
        exam.setExamId(id);
        exam.setExamCode("ENEM_2025");
        exam.setName("ENEM 2025");
        exam.setExamType("ENEM");
        exam.setYear(2025);
        exam.setStatus("PUBLISHED");
        when(examRepository.findForAdmin("", "")).thenReturn(List.of(exam));
        when(questionRepository.countByExamId(id)).thenReturn(45L);

        var result = service.listExams(null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).provaId()).isEqualTo(id.toString());
        assertThat(result.get(0).name()).isEqualTo("ENEM 2025");
        assertThat(result.get(0).status()).isEqualTo("PUBLISHED");
        assertThat(result.get(0).questionsCount()).isEqualTo(45L);
    }

    @Test
    void listExamsNormalizesQueryAndStatus() {
        when(examRepository.findForAdmin("fuvest", "DRAFT")).thenReturn(List.of());

        service.listExams("  fuvest  ", "draft");

        verify(examRepository).findForAdmin("fuvest", "DRAFT");
    }

    /** Guard: os metadados internos (admin-only) nunca podem aparecer na visão do aluno. */
    @Test
    void studentQuestionResponseDoesNotLeakInternalMetadata() {
        var names = new java.util.ArrayList<String>();
        for (var rc : com.platform.modules.exams.dto.QuestionResponse.class.getRecordComponents()) {
            names.add(rc.getName());
        }
        for (var rc : com.platform.modules.exams.dto.QuestionResponse.OptionResponse.class.getRecordComponents()) {
            names.add(rc.getName());
        }
        assertThat(names).doesNotContain("internalNote", "metadata", "tags");
    }
}
