package com.platform.modules.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.modules.admin.dto.ImportExamRequest;
import com.platform.modules.admin.dto.MetaEntryDto;
import com.platform.modules.admin.dto.ProvaDetailResponse;
import com.platform.modules.admin.dto.ProvaListItemResponse;
import com.platform.modules.admin.dto.ProvaUploadResponse;
import com.platform.modules.admin.dto.UpdateProvaMetadataRequest;
import com.platform.modules.admin.dto.UpdateQuestionRequest;
import com.platform.modules.admin.dto.AddImagesResponse;
import com.platform.modules.admin.entity.ProvaUpload;
import com.platform.modules.admin.entity.QuestionAsset;
import com.platform.modules.admin.pdf.ExtractedImage;
import com.platform.modules.admin.pdf.GabaritoPdfParser;
import com.platform.modules.admin.pdf.GabaritoResult;
import com.platform.modules.admin.pdf.PdfExamExtractor;
import com.platform.modules.admin.pdf.PdfExtractionResult;
import com.platform.modules.admin.repository.ProvaUploadRepository;
import com.platform.modules.admin.repository.QuestionAssetRepository;
import com.platform.modules.exams.QuestionLanguageUtil;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.repository.ExamAttemptRepository;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionOptionRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.storage.R2StorageService;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.image.ImageValidation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Upload e gestão de provas pelo admin (handoff-admin.md §3).
 *
 * MVP: arquivos .json (schema {@link ImportExamRequest}: {exam, questions}) são
 * transformados em Exam + exam_tags + Question + question_tags + answers, em status
 * DRAFT (não visíveis ao aluno até PUBLISHED). Arquivos .pdf são registrados como
 * REVIEW_REQUIRED — extração automática de PDF ainda não implementada.
 *
 * Imagens são referenciadas dentro do statement (|img|CODE.jpg|/img|) e gravadas no
 * Cloudflare R2 sob a key {@code questions/<nome-do-arquivo>}; o frontend resolve a URL
 * por convenção ({@code cdnBaseUrl/questions/CODE.jpg}). Sem R2 configurado, o storage
 * opera em no-op e nenhuma imagem é gravada.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminProvaService {

    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024; // 20 MB
    /** Teto de segurança para as listagens admin (bounda a resposta; paginação completa é evolução futura). */
    private static final int MAX_ADMIN_LIST = 500;
    private static final DateTimeFormatter DAY_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.of("America/Sao_Paulo"));
    private static final Set<String> VALID_LANGUAGES = Set.of("pt_br", "en", "es");
    private static final Set<String> VALID_TYPES = Set.of("single", "multiple");
    /**
     * Extrai o número real de um código de questão vindo do PDF, tanto no código do extrator ("Q110")
     * quanto no persistido/namespaced ("ADM-6A61AF-Q110") → "110". Ancorado em início ou após "-"
     * para não casar um "Q" no meio de outro token.
     */
    private static final Pattern QNUM = Pattern.compile("(?:^|-)Q(\\d+)");
    /** Ano (20xx) no nome do arquivo do PDF, para inferir metadados da prova. */
    private static final Pattern YEAR = Pattern.compile("(?<!\\d)(20\\d{2})(?!\\d)");

    private final ObjectMapper objectMapper;
    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final ProvaUploadRepository uploadRepository;
    private final QuestionAssetRepository questionAssetRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final RoletaSessionAnswerRepository roletaSessionAnswerRepository;
    private final R2StorageService r2;
    private final PdfExamExtractor pdfExtractor;
    private final GabaritoPdfParser gabaritoParser;
    private final ImportProgressRegistry importProgress;

    // ════════════════════════════════════════════════════════════════════════════
    //  POST /api/admin/provas
    // ════════════════════════════════════════════════════════════════════════════

    /** Compat: upload sem acompanhamento de progresso (usado pelos testes e chamadas antigas). */
    public ProvaUploadResponse upload(MultipartFile file, List<MultipartFile> images, String uploadedBy) {
        return upload(file, images, null, false, uploadedBy, null);
    }

    /** Compat: upload com progresso, sem PDF de gabarito. */
    public ProvaUploadResponse upload(MultipartFile file, List<MultipartFile> images, String uploadedBy, String jobId) {
        return upload(file, images, null, false, uploadedBy, jobId);
    }

    /** Compat: upload com gabarito, sem substituição (replace=false). */
    public ProvaUploadResponse upload(MultipartFile file, List<MultipartFile> images,
                                      MultipartFile gabarito, String uploadedBy, String jobId) {
        return upload(file, images, gabarito, false, uploadedBy, jobId);
    }

    /**
     * Upload com acompanhamento de progresso REAL: {@code jobId} (gerado no cliente) é usado para
     * publicar o andamento no {@link ImportProgressRegistry}, consultado por
     * {@code GET /progress/{jobId}} durante o processamento.
     *
     * <p>{@code gabarito} (opcional, só PDF): PDF de respostas do INEP. Quando presente, as questões
     * extraídas do PDF da prova têm a alternativa correta marcada pelo cruzamento número→letra
     * (ver {@link #handlePdf}).</p>
     *
     * <p>{@code replace}: se {@code true} e já existir prova com o mesmo {@code examCode}, a versão
     * anterior é <b>apagada</b> e a nova entra com os códigos limpos. Se {@code false}, colisão de
     * código retorna <b>409</b> (evita cópias com sufixo, que quebram o casamento TRI por CO_ITEM).</p>
     */
    @Transactional
    public ProvaUploadResponse upload(MultipartFile file, List<MultipartFile> images,
                                      MultipartFile gabarito, boolean replace, String uploadedBy, String jobId) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("Arquivo da prova é obrigatório");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw BusinessException.badRequest("Arquivo acima do limite de 20 MB");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        String ext = extensionOf(originalName);

        List<String> avisos = new ArrayList<>();

        try {
            if ("pdf".equals(ext)) {
                return handlePdf(file, originalName, images, gabarito, replace, uploadedBy, avisos, jobId);
            }
            if (!"json".equals(ext)) {
                throw BusinessException.badRequest("Formato não suportado — envie um arquivo .json ou .pdf");
            }

            ImportExamRequest payload = parseJson(file);
            if (payload.questions() == null || payload.questions().isEmpty()) {
                throw BusinessException.badRequest("Nenhuma questão encontrada no arquivo (campo \"questions\")");
            }

            return persistImport(payload, originalName, "json", List.of(), images, replace, uploadedBy, avisos, jobId);
        } finally {
            importProgress.finish(jobId);
        }
    }

    /**
     * Persiste um {@link ImportExamRequest} (vindo de JSON ou da extração de PDF) como Exam + tags +
     * questões + alternativas em status DRAFT, gravando as imagens (do upload e/ou extraídas do PDF).
     * É o ponto de convergência dos dois formatos de entrada — o comportamento do JSON é preservado.
     */
    private ProvaUploadResponse persistImport(ImportExamRequest payload, String originalName,
                                              String fileType, List<ExtractedImage> extractedImages,
                                              List<MultipartFile> uploadImages, boolean replace,
                                              String uploadedBy, List<String> avisos, String jobId) {
        ImportExamRequest.Exam examJson = payload.exam();
        String baseCode = (examJson != null && examJson.examCode() != null && !examJson.examCode().isBlank())
            ? examJson.examCode().trim()
            : "ADM-" + shortId();

        // Colisão de código: substitui a versão anterior (replace) ou bloqueia com 409. Nunca cria
        // cópia com sufixo — sufixo no question_code quebra o casamento TRI por CO_ITEM.
        if (examRepository.existsByExamCode(baseCode)) {
            if (replace) {
                examRepository.findByExamCode(baseCode).ifPresent(old -> deleteProva(old.getExamId()));
                // Empurra os DELETEs (exam + questões antigas) ao banco ANTES dos INSERTs da nova prova.
                // Sem isto, no flush único da transação o Hibernate executa os INSERTs antes dos DELETEs
                // e a prova nova colide com o exam_code/question_code da antiga (UNIQUE) → 500.
                examRepository.flush();
                avisos.add("Prova \"" + baseCode + "\" substituída — a versão anterior (e suas tentativas) foi removida.");
            } else {
                throw BusinessException.conflict("Já existe uma prova com o código \"" + baseCode
                    + "\". Confirme a substituição para trocar a versão anterior.");
            }
        }

        Exam exam = buildExam(examJson, baseCode, originalName);
        // Auto-liga a seleção de língua quando a prova traz questões de inglês E espanhol (ex.: ENEM
        // Dia 1), mesmo que o JSON não informe hasLanguageSelection. Uma escolha explícita "true" no
        // JSON é preservada; só complementamos a omissão.
        if (!exam.isHasLanguageSelection() && hasBothForeignLanguages(payload.questions())) {
            exam.setHasLanguageSelection(true);
            avisos.add("Seleção de língua estrangeira ativada automaticamente (detectadas questões de inglês e espanhol).");
        }
        examRepository.save(exam);

        int persisted = persistQuestions(exam, payload.questions(), "", avisos, jobId);

        // Persiste a linha-pai ANTES das imagens: question_assets.prova_upload_id tem FK para
        // prova_uploads. saveAndFlush garante que a linha exista no banco antes dos inserts de asset.
        ProvaUpload record = newUpload(exam.getExamId(), originalName, fileType,
            exam.getName(), persisted, 0, "DRAFT", uploadedBy, null);
        uploadRepository.saveAndFlush(record);

        int imgTotal = countNonEmpty(uploadImages) + (extractedImages != null ? extractedImages.size() : 0);
        importProgress.start(jobId, "images", imgTotal);
        int storedImages = persistImages(uploadImages, record.getUploadId(), avisos, jobId, imgTotal, 0)
            + persistExtractedImages(extractedImages, record.getUploadId(), avisos, jobId, imgTotal,
                                     countNonEmpty(uploadImages));
        record.setImagesDetected(storedImages);
        uploadRepository.save(record);

        log.info("event=prova_uploaded provaId={} code={} type={} questoes={} imagens={} by={}",
            exam.getExamId(), exam.getExamCode(), fileType, persisted, storedImages, uploadedBy);

        return new ProvaUploadResponse(
            record.getUploadId().toString(), exam.getExamId().toString(),
            persisted, storedImages, "DRAFT", avisos
        );
    }

    /**
     * Caminho do PDF (LeitorPdf — Fase 1): tenta a extração mecânica. Se ao menos uma questão for
     * segmentada, importa como rascunho DRAFT (mesmo pipeline do JSON); caso contrário, cai no
     * registro manual {@code REVIEW_REQUIRED}. Falha de leitura do PDF também cai no fallback seguro.
     */
    private ProvaUploadResponse handlePdf(MultipartFile file, String originalName,
                                          List<MultipartFile> images, MultipartFile gabarito,
                                          boolean replace, String uploadedBy, List<String> avisos, String jobId) {
        PdfExtractionResult result;
        try {
            result = pdfExtractor.extract(file, stripExtension(originalName));
        } catch (Exception e) {
            log.warn("event=prova_pdf_extract_failed file={} error={}", originalName, e.getMessage());
            avisos.add("Não foi possível ler o PDF automaticamente (arquivo protegido ou digitalizado).");
            return registerPdfForReview(originalName, images, uploadedBy, avisos, jobId);
        }

        avisos.addAll(result.warnings());

        if (result.request().questions() == null || result.request().questions().isEmpty()) {
            avisos.add("Nenhuma questão foi detectada automaticamente no PDF — estruture o conteúdo manualmente.");
            return registerPdfForReview(originalName, images, uploadedBy, avisos, jobId);
        }

        // Gabarito opcional (PDF de respostas): cruza número→letra e marca a alternativa correta.
        GabaritoResult gab = parseGabarito(gabarito, avisos);
        // Enriquece: gabarito (correta) + metadados de conteúdo (área/disciplina por faixa) +
        // metadados da prova (origem: examType/ano/dia inferidos do nome do arquivo).
        ImportExamRequest enriched = enrichPdfImport(result.request(), gab, originalName, avisos);

        if (gab == null) {
            avisos.add("Rascunho gerado automaticamente do PDF — revise enunciados, marque o gabarito "
                + "(nenhum PDF de respostas enviado) e converta fórmulas antes de publicar.");
        } else {
            avisos.add("Rascunho gerado automaticamente do PDF com gabarito aplicado — "
                + "revise enunciados e converta fórmulas antes de publicar.");
        }
        return persistImport(enriched, originalName, "pdf",
            result.images(), images, replace, uploadedBy, avisos, jobId);
    }

    /** Lê o PDF de gabarito (se enviado); falha de leitura vira aviso e segue sem cruzamento. */
    private GabaritoResult parseGabarito(MultipartFile gabarito, List<String> avisos) {
        if (gabarito == null || gabarito.isEmpty()) return null;
        if (!"pdf".equals(extensionOf(gabarito.getOriginalFilename() != null
                ? gabarito.getOriginalFilename() : ""))) {
            avisos.add("Arquivo de gabarito ignorado — envie o gabarito em PDF.");
            return null;
        }
        try {
            GabaritoResult gab = gabaritoParser.parse(gabarito);
            if (gab.byNumber().isEmpty()) {
                avisos.add("PDF de gabarito recebido, mas nenhuma resposta foi reconhecida — verifique o arquivo.");
                return null;
            }
            return gab;
        } catch (Exception e) {
            log.warn("event=prova_gabarito_parse_failed error={}", e.getMessage());
            avisos.add("Não foi possível ler o PDF de gabarito — o cruzamento não foi aplicado.");
            return null;
        }
    }

    // ── Enriquecimento do import de PDF (gabarito + metadados) ───────────────────

    /**
     * Aplica ao rascunho extraído: (1) a alternativa correta pelo cruzamento com o gabarito, (2) a
     * área/disciplina por faixa de numeração do ENEM (só quando a extração não trouxe subject) e como
     * tag, e (3) os metadados da prova (examType/ano/dia → origem "ENEM 2025"). Reporta um resumo do
     * cruzamento nos avisos.
     */
    private ImportExamRequest enrichPdfImport(ImportExamRequest req, GabaritoResult gab,
                                              String originalName, List<String> avisos) {
        List<ImportExamRequest.Question> out = new ArrayList<>();
        int total = req.questions().size();
        int applied = 0, annulled = 0, mismatch = 0, unmatched = 0, areaFilled = 0;

        // Prova de língua estrangeira (Dia 1): as questões 1–5 aparecem em inglês E espanhol, com o
        // mesmo número. 1ª ocorrência do número repetido = inglês, 2ª = espanhol (convenção do caderno).
        Map<Integer, Integer> occurrences = new HashMap<>();
        for (ImportExamRequest.Question q : req.questions()) {
            int n = numberOf(q.questionCode());
            if (n > 0) occurrences.merge(n, 1, Integer::sum);
        }
        boolean hasLanguage = occurrences.values().stream().anyMatch(c -> c >= 2);
        Map<Integer, Integer> seen = new HashMap<>();
        int ingles = 0, espanhol = 0;

        for (ImportExamRequest.Question q : req.questions()) {
            int n = numberOf(q.questionCode());

            // Língua (optionText): 1ª ocorrência do número repetido = inglês, 2ª = espanhol.
            String optionText = q.optionText();
            String lang = null;
            if (n > 0 && occurrences.getOrDefault(n, 0) >= 2) {
                int rank = seen.merge(n, 1, Integer::sum) - 1;
                if (rank == 0) { lang = "ingles"; ingles++; }
                else if (rank == 1) { lang = "espanhol"; espanhol++; }
                if (lang != null) optionText = lang;
            }

            // Área/disciplina por faixa (só preenche se veio vazia da extração) + tag.
            String area = areaByNumber(n);
            String subject = q.subject();
            if ((subject == null || subject.isBlank()) && area != null) {
                subject = area;
                areaFilled++;
            }
            List<String> tags = withAreaTag(q.tags(), area);

            // Gabarito → marca a alternativa correta (respeitando a língua da questão).
            List<ImportExamRequest.Answer> answers = q.answers();
            if (gab != null && n > 0) {
                if (lang == null && gab.isAnnulled(n)) {
                    annulled++;
                } else {
                    String letter = letterForLang(gab, n, lang);
                    if (letter == null) {
                        unmatched++;
                    } else {
                        boolean hit = false;
                        List<ImportExamRequest.Answer> na = new ArrayList<>();
                        for (ImportExamRequest.Answer a : answers) {
                            boolean correct = a.label() != null && a.label().trim().equalsIgnoreCase(letter);
                            hit = hit || correct;
                            na.add(new ImportExamRequest.Answer(a.label(), a.text(), correct, a.comment()));
                        }
                        answers = na;
                        if (hit) applied++; else mismatch++;
                    }
                }
            }

            out.add(new ImportExamRequest.Question(
                q.questionCode(), q.coItem(), q.language(), q.questionType(), q.difficulty(),
                subject, optionText, tags, q.statement(), answers));
        }

        if (gab != null) {
            StringBuilder sb = new StringBuilder("Gabarito: ")
                .append(applied).append("/").append(total).append(" questões com alternativa correta marcada");
            if (annulled > 0) sb.append("; ").append(annulled).append(" anulada(s)");
            if (mismatch > 0) sb.append("; ").append(mismatch)
                .append(" com letra do gabarito sem alternativa correspondente (revise)");
            if (unmatched > 0) sb.append("; ").append(unmatched).append(" sem gabarito no PDF");
            avisos.add(sb.append(".").toString());
        }
        if (areaFilled > 0) {
            avisos.add("Área/disciplina preenchida por faixa em " + areaFilled + " questão(ões) (padrão ENEM).");
        }
        if (hasLanguage) {
            avisos.add("Prova com língua estrangeira: " + ingles + " questão(ões) de inglês e "
                + espanhol + " de espanhol marcadas; seleção de idioma ativada.");
        }

        return new ImportExamRequest(
            inferExamMeta(req.exam(), originalName, req.questions(), hasLanguage), out);
    }

    /** Letra do gabarito respeitando a língua da questão (inglês/espanhol para 1–5); senão a comum. */
    private String letterForLang(GabaritoResult gab, int n, String lang) {
        if ("espanhol".equals(lang)) {
            String s = gab.spanishFor(n);
            if (s != null) return s;
        } else if ("ingles".equals(lang)) {
            String e = gab.englishFor(n);
            if (e != null) return e;
        }
        return gab.letterFor(n);
    }

    /** ENEM: faixa de numeração da questão → área/disciplina oficial. Fora das faixas → null. */
    private String areaByNumber(int n) {
        if (n >= 1 && n <= 45) return "Linguagens, Códigos e suas Tecnologias";
        if (n >= 46 && n <= 90) return "Ciências Humanas e suas Tecnologias";
        if (n >= 91 && n <= 135) return "Ciências da Natureza e suas Tecnologias";
        if (n >= 136 && n <= 180) return "Matemática e suas Tecnologias";
        return null;
    }

    /** Número real da questão a partir do código "Q{n}" do extrator; -1 se não houver. */
    private int numberOf(String questionCode) {
        if (questionCode == null) return -1;
        Matcher m = QNUM.matcher(questionCode);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private List<String> withAreaTag(List<String> tags, String area) {
        List<String> out = new ArrayList<>();
        if (tags != null) out.addAll(tags);
        if (area != null && out.stream().noneMatch(t -> t != null && t.equalsIgnoreCase(area))) {
            out.add(area);
        }
        return out;
    }

    /**
     * Infere metadados da prova a partir do nome do arquivo + faixa de numeração: se as questões
     * caem em 1–180 (estrutura ENEM), define examType=ENEM, ano (do nome) e dia (1 se ≤90, senão 2),
     * montando a origem "ENEM {ano}". Fora disso, mantém o que veio da extração.
     */
    private ImportExamRequest.Exam inferExamMeta(ImportExamRequest.Exam base, String originalName,
                                                 List<ImportExamRequest.Question> questions,
                                                 boolean hasLanguage) {
        Integer year = parseYear(originalName);
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (ImportExamRequest.Question q : questions) {
            int n = numberOf(q.questionCode());
            if (n > 0) { min = Math.min(min, n); max = Math.max(max, n); }
        }
        boolean enem = max >= 1 && max <= 180 && min >= 1;

        String examType = enem ? "ENEM" : (base != null ? base.examType() : null);
        Integer examDay = enem ? (min >= 91 ? 2 : 1) : (base != null ? base.examDay() : null);
        String name = (base != null) ? base.name() : null;
        if (enem && year != null) name = "ENEM " + year + " — Dia " + examDay;

        List<String> tags = new ArrayList<>();
        if (base != null && base.tags() != null) tags.addAll(base.tags());
        if (enem) {
            addUnique(tags, "ENEM");
            if (year != null) addUnique(tags, "ENEM " + year);
        }

        Integer duration = base != null ? base.durationMinutes() : null;
        Boolean hasLang = hasLanguage || (base != null && Boolean.TRUE.equals(base.hasLanguageSelection()));
        String code = base != null ? base.examCode() : null;
        return new ImportExamRequest.Exam(code, name, year, examType, examDay, duration, tags, hasLang);
    }

    private Integer parseYear(String s) {
        if (s == null) return null;
        Matcher m = YEAR.matcher(s);
        return m.find() ? Integer.parseInt(m.group()) : null;
    }

    private void addUnique(List<String> list, String v) {
        if (list.stream().noneMatch(t -> t != null && t.equalsIgnoreCase(v))) list.add(v);
    }

    private ProvaUploadResponse registerPdfForReview(String fileName, List<MultipartFile> images,
                                                      String uploadedBy, List<String> avisos, String jobId) {
        String examName = stripExtension(fileName);
        ProvaUpload record = newUpload(null, fileName, "pdf", examName, 0, 0,
            "REVIEW_REQUIRED", uploadedBy, "Extração automática de PDF ainda não suportada");
        uploadRepository.saveAndFlush(record); // linha-pai antes dos question_assets (FK)
        int imgTotal = countNonEmpty(images);
        importProgress.start(jobId, "images", imgTotal);
        int storedImages = persistImages(images, record.getUploadId(), avisos, jobId, imgTotal, 0);
        record.setImagesDetected(storedImages);
        uploadRepository.save(record);
        log.info("event=prova_pdf_review uploadId={} imagens={} by={}",
            record.getUploadId(), storedImages, uploadedBy);

        List<String> msgs = new ArrayList<>(avisos);
        msgs.add("PDF recebido — a extração das questões deve ser feita manualmente (não automatizada nesta versão).");
        return new ProvaUploadResponse(
            record.getUploadId().toString(), null, 0, storedImages, "REVIEW_REQUIRED", msgs
        );
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  GET /api/admin/provas
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional(readOnly = true)
    public List<ProvaListItemResponse> list(String status) {
        List<ProvaUpload> uploads = (status == null || status.isBlank())
            ? uploadRepository.findAllByOrderByCreatedAtDesc()
            : uploadRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase(Locale.ROOT));

        if (uploads.size() > MAX_ADMIN_LIST) {
            log.warn("event=admin_list_truncated list=provas total={} cap={}", uploads.size(), MAX_ADMIN_LIST);
            uploads = uploads.subList(0, MAX_ADMIN_LIST);
        }

        return uploads.stream().map(u -> new ProvaListItemResponse(
            u.getUploadId().toString(),
            u.getExamId() != null ? u.getExamId().toString() : null,
            u.getFileName(),
            u.getFileType(),
            u.getExamName(),
            u.getQuestionsDetected(),
            u.getImagesDetected(),
            u.getStatus(),
            u.getCreatedAt() != null ? DAY_FMT.format(u.getCreatedAt()) : null
        )).toList();
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  GET /api/admin/provas/exams  — todas as provas do sistema (para edição)
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional(readOnly = true)
    public List<com.platform.modules.admin.dto.ExamListItemResponse> listExams(String q, String status) {
        String qn = q == null ? "" : q.trim();
        String st = (status == null || status.isBlank()) ? "" : status.trim().toUpperCase(Locale.ROOT);
        List<com.platform.modules.exams.entity.Exam> exams = examRepository.findForAdmin(qn, st);
        if (exams.size() > MAX_ADMIN_LIST) {
            log.warn("event=admin_list_truncated list=exams total={} cap={}", exams.size(), MAX_ADMIN_LIST);
            exams = exams.subList(0, MAX_ADMIN_LIST);
        }
        return exams.stream()
            .map(e -> new com.platform.modules.admin.dto.ExamListItemResponse(
                e.getExamId().toString(), e.getExamCode(), e.getName(), e.getExamType(),
                e.getYear(), e.getStatus(), questionRepository.countByExamId(e.getExamId())))
            .toList();
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  PATCH /api/admin/provas/{provaId}/status
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public void updateStatus(UUID provaId, String status) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        exam.setStatus(status);
        exam.setUpdatedAt(Instant.now());
        examRepository.save(exam);

        var uploads = uploadRepository.findByExamId(provaId);
        Instant now = Instant.now();
        uploads.forEach(u -> {
            u.setStatus(status);
            u.setUpdatedAt(now);
        });
        uploadRepository.saveAll(uploads);

        log.info("event=prova_status_changed provaId={} status={}", provaId, status);
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  GET /api/admin/provas/{provaId}  — detalhe para revisão (com gabarito)
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional(readOnly = true)
    public ProvaDetailResponse getDetail(UUID provaId) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        String origin = com.platform.modules.exams.ExamOriginUtil.originLabel(exam);
        List<ProvaDetailResponse.Question> questions = questionRepository.findByExamIdWithOptions(provaId)
            .stream()
            .map(q -> new ProvaDetailResponse.Question(
                q.getQuestionId().toString(),
                q.getQuestionCode(),
                q.getSourceQuestionCode(),
                q.getCoItem(),
                q.getStatement(),
                q.getDifficulty(),
                q.getSubject(),
                q.getLanguage(),
                q.getQuestionType(),
                q.getOptionText(),
                q.getOptions().stream()
                    .map(o -> new ProvaDetailResponse.Answer(
                        o.getAnswerId().toString(), o.getLabel(), o.getStatement(),
                        o.isCorrect(), o.getPosition(), o.getComment()))
                    .toList(),
                new HashSet<>(q.getTags()),        // materializa o Set lazy
                q.getInternalNote(),
                toMetaList(q.getMetadata()),
                origin, exam.getYear(), exam.getExamType()
            ))
            .toList();

        // Cópia materializada: o Set lazy não pode ser serializado fora da transação.
        Set<String> tags = new HashSet<>(exam.getTags());

        return new ProvaDetailResponse(
            exam.getExamId().toString(), exam.getExamCode(), exam.getName(),
            exam.getExamType(), exam.getYear(), exam.getExamDay(), exam.getDuration(),
            exam.getStatus(), exam.isHasLanguageSelection(), tags, questions
        );
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  GET /api/admin/provas/{provaId}/export  — gera o JSON no schema de importação
    // ════════════════════════════════════════════════════════════════════════════

    /**
     * Reconstrói o JSON de importação ({@link ImportExamRequest}) a partir do que está no banco.
     * É o inverso do upload: o resultado pode ser reimportado (round-trip). As questões saem na
     * ordem da prova (position) e as alternativas por position; o gabarito e os comentários
     * didáticos são incluídos. O {@code questionCode} exportado prefere o código original do JSON
     * ({@code source_question_code}), caindo para o {@code question_code} quando ausente.
     */
    @Transactional(readOnly = true)
    public ImportExamRequest exportExam(UUID provaId) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        List<ImportExamRequest.Question> questions = questionRepository.findByExamIdWithOptions(provaId)
            .stream()
            .map(q -> new ImportExamRequest.Question(
                q.getSourceQuestionCode() != null ? q.getSourceQuestionCode() : q.getQuestionCode(),
                q.getCoItem(),
                q.getLanguage(),
                q.getQuestionType(),
                q.getDifficulty(),
                q.getSubject(),
                q.getOptionText(),
                new ArrayList<>(q.getTags()),      // materializa o Set lazy
                q.getStatement(),
                q.getOptions().stream()
                    .sorted(java.util.Comparator.comparingInt(QuestionOption::getPosition))
                    .map(o -> new ImportExamRequest.Answer(
                        o.getLabel(), o.getStatement(), o.isCorrect(), o.getComment()))
                    .toList()
            ))
            .toList();

        ImportExamRequest.Exam examDto = new ImportExamRequest.Exam(
            exam.getExamCode(), exam.getName(), exam.getYear(), exam.getExamType(),
            exam.getExamDay(), exam.getDuration(), new ArrayList<>(exam.getTags()),
            exam.isHasLanguageSelection()
        );

        return new ImportExamRequest(examDto, questions);
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  PUT /api/admin/provas/{provaId}/questions/{questionId}  — editar questão
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public ProvaDetailResponse.Question updateQuestion(UUID provaId, UUID questionId, UpdateQuestionRequest req) {
        Question question = questionRepository.findById(questionId)
            .orElseThrow(() -> BusinessException.notFound("Questão"));
        if (!provaId.equals(question.getExamId())) {
            throw BusinessException.notFound("Questão"); // não pertence a esta prova
        }

        String type = normalizeType(req.questionType() != null ? req.questionType() : question.getQuestionType());
        long correctCount = req.answers().stream()
            .filter(UpdateQuestionRequest.AnswerInput::correct)
            .count();
        // correctCount == 0 é permitido: questão anulada (sem gabarito) pode ser salva.
        if ("single".equals(type) && correctCount > 1) {
            throw BusinessException.badRequest("Questão de escolha única deve ter exatamente uma alternativa correta.");
        }

        if (req.statement() != null) question.setStatement(req.statement());
        if (req.difficulty() != null) question.setDifficulty(req.difficulty());
        if (req.subject() != null) question.setSubject(req.subject());
        question.setQuestionType(type);
        // Metadados internos (admin-only). null = campo não enviado → mantém o atual.
        if (req.tags() != null) question.setTags(cleanTags(req.tags()));
        if (req.internalNote() != null) question.setInternalNote(blankToNull(req.internalNote()));
        if (req.metadata() != null) question.setMetadata(cleanMetadata(req.metadata()));
        questionRepository.save(question);

        // Atualiza as alternativas in-place (reaproveita o answer_id existente) em vez de apagar e
        // recriar. Apagar as alternativas quebra a FK ON DELETE RESTRICT das respostas de alunos
        // (attempt_answers/roleta_session_answers → answers.answer_id) quando a questão já foi
        // respondida em produção — o que gerava HTTP 500 ao editar uma questão de prova publicada.
        List<ProvaDetailResponse.Answer> dto = syncOptions(question, req.answers());

        // A prova (origem/ano/tipo) é a mesma para exibição do DTO retornado.
        Exam exam = examRepository.findById(provaId).orElse(null);
        String origin = com.platform.modules.exams.ExamOriginUtil.originLabel(exam);

        log.info("event=prova_question_edited provaId={} questionId={} type={}", provaId, questionId, type);

        return new ProvaDetailResponse.Question(
            question.getQuestionId().toString(), question.getQuestionCode(),
            question.getSourceQuestionCode(), question.getCoItem(),
            question.getStatement(), question.getDifficulty(), question.getSubject(),
            question.getLanguage(), question.getQuestionType(), question.getOptionText(), dto,
            new HashSet<>(question.getTags()), question.getInternalNote(),
            toMetaList(question.getMetadata()),
            origin, exam != null ? exam.getYear() : null, exam != null ? exam.getExamType() : null
        );
    }

    /**
     * Sincroniza as alternativas de uma questão a partir do request, editando as existentes
     * <b>in-place</b> (reaproveitando o {@code answer_id}) para não quebrar a FK ON DELETE RESTRICT
     * das respostas de alunos. Só remove alternativas quando o admin reduz a quantidade.
     */
    private List<ProvaDetailResponse.Answer> syncOptions(Question question, List<UpdateQuestionRequest.AnswerInput> answers) {
        List<QuestionOption> existing = new ArrayList<>(
            questionOptionRepository.findByQuestionIdOrdered(question.getQuestionId()));
        List<QuestionOption> toSave = new ArrayList<>();
        List<ProvaDetailResponse.Answer> dto = new ArrayList<>();

        for (int i = 0; i < answers.size(); i++) {
            UpdateQuestionRequest.AnswerInput a = answers.get(i);
            QuestionOption opt;
            if (i < existing.size()) {
                opt = existing.get(i); // reaproveita a alternativa (mantém answer_id → FK dos alunos intacta)
            } else {
                opt = new QuestionOption();
                opt.setAnswerId(UUID.randomUUID());
                opt.setQuestion(question);
            }
            opt.setLabel(a.label() != null && !a.label().isBlank() ? a.label().trim() : letterLabel(i));
            opt.setStatement(a.text() != null ? a.text() : "");
            opt.setCorrect(a.correct());
            opt.setPosition(i);
            opt.setComment(blankToNull(a.comment()));
            toSave.add(opt);
            dto.add(new ProvaDetailResponse.Answer(
                opt.getAnswerId().toString(), opt.getLabel(), opt.getStatement(),
                opt.isCorrect(), opt.getPosition(), opt.getComment()));
        }
        questionOptionRepository.saveAll(toSave);

        // Remove só as alternativas que sobraram (o admin reduziu a quantidade). Uma alternativa já
        // respondida por aluno não pode ser removida (FK RESTRICT) — nesse caso a exceção sobe como
        // erro, mas a edição comum (mesma quantidade de alternativas) não apaga nada.
        if (existing.size() > answers.size()) {
            questionOptionRepository.deleteAll(existing.subList(answers.size(), existing.size()));
        }
        return dto;
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  POST /api/admin/provas/{provaId}/questions  — adicionar questão em branco
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public ProvaDetailResponse.Question addQuestion(UUID provaId) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        long count = questionRepository.countByExamId(provaId);
        String code = exam.getExamCode() + "-Q" + (count + 1) + "-" + shortId();

        Instant now = Instant.now();
        Question question = new Question();
        question.setQuestionId(UUID.randomUUID());
        question.setExamId(provaId);
        question.setQuestionCode(code);
        question.setStatement("");
        question.setLanguage("pt_br");
        question.setQuestionType("single");
        question.setDifficulty("MEDIUM");
        question.setSubject("");
        question.setCreatedAt(now);
        questionRepository.save(question);

        // 5 alternativas em branco (A–E), nenhuma correta ainda.
        List<ProvaDetailResponse.Answer> dto = new ArrayList<>();
        List<QuestionOption> options = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            QuestionOption opt = new QuestionOption();
            opt.setAnswerId(UUID.randomUUID());
            opt.setQuestion(question);
            opt.setLabel(letterLabel(i));
            opt.setStatement("");
            opt.setCorrect(false);
            opt.setPosition(i);
            options.add(opt);
            dto.add(new ProvaDetailResponse.Answer(
                opt.getAnswerId().toString(), opt.getLabel(), "", false, i, null));
        }
        questionOptionRepository.saveAll(options);

        log.info("event=prova_question_added provaId={} questionId={}", provaId, question.getQuestionId());
        return new ProvaDetailResponse.Question(
            question.getQuestionId().toString(), code, null, null, "", "MEDIUM", "",
            "pt_br", "single", null, dto,
            new HashSet<>(), null, List.of(),
            com.platform.modules.exams.ExamOriginUtil.originLabel(exam), exam.getYear(), exam.getExamType()
        );
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  DELETE /api/admin/provas/{provaId}/questions/{questionId}
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public void deleteQuestion(UUID provaId, UUID questionId) {
        Question question = questionRepository.findById(questionId)
            .orElseThrow(() -> BusinessException.notFound("Questão"));
        if (!provaId.equals(question.getExamId())) {
            throw BusinessException.notFound("Questão");
        }
        questionOptionRepository.deleteByQuestionId(questionId);
        questionRepository.delete(question);
        log.info("event=prova_question_deleted provaId={} questionId={}", provaId, questionId);
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  DELETE /api/admin/provas/{provaId}  — excluir prova inteira
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public void deleteProva(UUID provaId) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        // Limpa os filhos que travam a exclusão das questões (FK RESTRICT/NO ACTION em prova jogada):
        // tentativas (cascata do BD apaga attempt_answers) e respostas da roleta que citam as questões.
        examAttemptRepository.deleteByExamId(provaId);
        roletaSessionAnswerRepository.deleteByExamId(provaId);

        // Sem JOIN FETCH das opções: carregar as opções no contexto de persistência e
        // depois bulk-deletá-las deixa instâncias gerenciadas órfãs que quebram o flush
        // (TransientObjectException). Os ids bastam para apagar as opções por questão.
        List<Question> questions = questionRepository.findByExamIdOrdered(provaId);
        for (Question q : questions) {
            questionOptionRepository.deleteByQuestionId(q.getQuestionId());
        }
        questionRepository.deleteAll(questions);

        // Apaga os objetos das imagens no R2 e os registros de asset antes de remover os uploads.
        var uploads = uploadRepository.findByExamId(provaId);
        for (ProvaUpload u : uploads) {
            List<QuestionAsset> assets = questionAssetRepository.findByProvaUploadId(u.getUploadId());
            r2.deleteKeys(assets.stream().map(QuestionAsset::getStorageKey).toList());
            questionAssetRepository.deleteAll(assets);
        }
        uploadRepository.deleteAll(uploads);
        examRepository.delete(exam);

        log.info("event=prova_deleted provaId={} questoes={}", provaId, questions.size());
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  POST /api/admin/provas/{provaId}/images  — enviar imagens avulsas
    // ════════════════════════════════════════════════════════════════════════════

    /** Compat: envio de imagens sem acompanhamento de progresso (testes e chamadas antigas). */
    public AddImagesResponse addImages(UUID provaId, List<MultipartFile> images) {
        return addImages(provaId, images, null);
    }

    @Transactional
    public AddImagesResponse addImages(UUID provaId, List<MultipartFile> images, String jobId) {
        examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));
        if (images == null || images.stream().allMatch(i -> i == null || i.isEmpty())) {
            throw BusinessException.badRequest("Envie ao menos uma imagem");
        }
        // Linka ao upload da prova (se houver); caso contrário, asset sem upload (provaUploadId nulo).
        UUID uploadId = uploadRepository.findByExamId(provaId).stream()
            .map(ProvaUpload::getUploadId).findFirst().orElse(null);

        List<String> avisos = new ArrayList<>();
        try {
            int imgTotal = countNonEmpty(images);
            importProgress.start(jobId, "images", imgTotal);
            int stored = persistImages(images, uploadId, avisos, jobId, imgTotal, 0);
            log.info("event=prova_images_added provaId={} stored={}", provaId, stored);
            return new AddImagesResponse(stored, avisos);
        } finally {
            importProgress.finish(jobId);
        }
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  GET /api/admin/provas/progress/{jobId}  — progresso REAL do processamento
    // ════════════════════════════════════════════════════════════════════════════

    /** Progresso atual de uma importação em andamento; {@code pending} quando o job é desconhecido. */
    public com.platform.modules.admin.dto.ImportProgressResponse getProgress(String jobId) {
        ImportProgressRegistry.Progress p = importProgress.get(jobId);
        if (p == null) return com.platform.modules.admin.dto.ImportProgressResponse.pending();
        return new com.platform.modules.admin.dto.ImportProgressResponse(
            p.phase(), p.current(), p.total(), p.done());
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  PUT /api/admin/provas/{provaId}  — editar metadados
    // ════════════════════════════════════════════════════════════════════════════

    @Transactional
    public void updateMetadata(UUID provaId, UpdateProvaMetadataRequest req) {
        Exam exam = examRepository.findById(provaId)
            .orElseThrow(() -> BusinessException.notFound("Prova"));

        if (req.name() != null && !req.name().isBlank()) exam.setName(req.name().trim());
        if (req.examType() != null && !req.examType().isBlank()) exam.setExamType(req.examType().trim());
        if (req.year() != null) exam.setYear(req.year());
        if (req.examDay() != null) exam.setExamDay(req.examDay());
        if (req.durationMinutes() != null) exam.setDuration(req.durationMinutes());
        if (req.tags() != null) exam.setTags(cleanTags(req.tags()));
        if (req.hasLanguageSelection() != null) exam.setHasLanguageSelection(req.hasLanguageSelection());
        exam.setUpdatedAt(Instant.now());
        examRepository.save(exam);

        // Mantém o nome exibido na lista de uploads em sincronia.
        if (req.name() != null && !req.name().isBlank()) {
            var uploads = uploadRepository.findByExamId(provaId);
            uploads.forEach(u -> u.setExamName(req.name().trim()));
            uploadRepository.saveAll(uploads);
        }

        log.info("event=prova_metadata_edited provaId={}", provaId);
    }

    // ════════════════════════════════════════════════════════════════════════════
    //  Construção / persistência
    // ════════════════════════════════════════════════════════════════════════════

    private ImportExamRequest parseJson(MultipartFile file) {
        try {
            return objectMapper.readValue(file.getInputStream(), ImportExamRequest.class);
        } catch (Exception e) {
            log.warn("event=prova_json_invalid error={}", e.getMessage());
            throw BusinessException.badRequest("JSON inválido — não foi possível interpretar o arquivo");
        }
    }

    /** True quando a prova tem questões de inglês E espanhol (auto-liga a seleção de língua). */
    private boolean hasBothForeignLanguages(List<ImportExamRequest.Question> questions) {
        if (questions == null) return false;
        boolean en = false, es = false;
        for (ImportExamRequest.Question q : questions) {
            String f = QuestionLanguageUtil.foreignLanguageOf(q.language(), q.optionText(), q.questionCode());
            if ("en".equals(f)) en = true;
            else if ("es".equals(f)) es = true;
            if (en && es) return true;
        }
        return false;
    }

    private Exam buildExam(ImportExamRequest.Exam json, String examCode, String fileName) {
        String name = (json != null && json.name() != null && !json.name().isBlank())
            ? json.name().trim()
            : stripExtension(fileName);

        Instant now = Instant.now();
        Exam exam = new Exam();
        exam.setExamId(UUID.randomUUID());
        exam.setExamCode(examCode);
        exam.setName(name);
        exam.setStatus("DRAFT");
        exam.setCreatedAt(now);
        exam.setUpdatedAt(now);
        if (json != null) {
            exam.setExamType(blankToDefault(json.examType(), "CUSTOM"));
            exam.setYear(json.year());
            exam.setExamDay(json.examDay());
            exam.setDuration(json.durationMinutes());
            exam.setTags(cleanTags(json.tags()));
            exam.setHasLanguageSelection(Boolean.TRUE.equals(json.hasLanguageSelection()));
        } else {
            exam.setExamType("CUSTOM");
        }
        return exam;
    }

    private int persistQuestions(Exam exam, List<ImportExamRequest.Question> questions,
                                 String codeSuffix, List<String> avisos, String jobId) {
        Instant now = Instant.now();
        int index = 0;
        int persisted = 0;
        int total = questions.size();
        importProgress.start(jobId, "questions", total);

        Set<String> usedCodes = new HashSet<>();
        for (ImportExamRequest.Question q : questions) {
            index++;
            String raw = q.questionCode() != null ? q.questionCode().trim() : "";
            String code;
            if (!raw.isBlank()) {
                // "Q{n}" do extrator de PDF traz só o número real (não é global) → prefixa com o
                // exam_code (único) para não violar a unicidade de question_code entre importações/dias.
                code = raw.matches("Q\\d+")
                    ? exam.getExamCode() + "-" + raw + codeSuffix
                    : raw + codeSuffix;
            } else {
                code = exam.getExamCode() + "-Q" + index;
            }
            // Blindagem contra número repetido dentro do mesmo import (ex.: "QUESTÃO 91" citada 2x):
            // o índice sequencial garante unicidade sem depender do PDF.
            if (!usedCodes.add(code)) {
                code = code + "-" + index;
                usedCodes.add(code);
            }

            if (q.statement() == null || q.statement().isBlank()) {
                avisos.add("Questão " + questionRef(code, index) + ": sem enunciado.");
            }

            Question question = new Question();
            question.setQuestionId(UUID.randomUUID());
            question.setExamId(exam.getExamId());
            question.setQuestionCode(code);
            question.setSourceQuestionCode(raw.isBlank() ? null : raw); // questionCode original do JSON
            question.setCoItem(blankToNull(q.coItem())); // CO_ITEM do INEP (chave TRI), sem tocar no código
            question.setPosition(index); // ordem da prova (sequência do import), independente do CO_ITEM
            question.setStatement(q.statement());
            question.setLanguage(normalizeLanguage(q.language()));
            question.setQuestionType(normalizeType(q.questionType()));
            question.setOptionText(blankToNull(q.optionText()));
            question.setDifficulty(mapDifficulty(q.difficulty()));
            question.setSubject(q.subject());
            question.setCreatedAt(now);
            question.setTags(cleanTags(q.tags()));
            questionRepository.save(question);

            persistOptions(question, q, questionRef(code, index), avisos);
            persisted++;
            importProgress.advance(jobId, "questions", persisted, total);
        }
        return persisted;
    }

    private void persistOptions(Question question, ImportExamRequest.Question q, String qref, List<String> avisos) {
        List<ImportExamRequest.Answer> answers = q.answers();
        if (answers == null || answers.isEmpty()) {
            avisos.add("Questão " + qref + ": sem alternativas.");
            return;
        }

        boolean anyCorrect = false;
        List<QuestionOption> options = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            ImportExamRequest.Answer a = answers.get(i);
            boolean correct = Boolean.TRUE.equals(a.correct());
            anyCorrect = anyCorrect || correct;

            QuestionOption opt = new QuestionOption();
            opt.setAnswerId(UUID.randomUUID());
            opt.setQuestion(question);
            opt.setLabel(a.label() != null && !a.label().isBlank() ? a.label().trim() : letterLabel(i));
            opt.setStatement(a.text() != null ? a.text() : "");
            opt.setCorrect(correct);
            opt.setPosition(i);
            opt.setComment(blankToNull(a.comment()));
            options.add(opt);
        }
        questionOptionRepository.saveAll(options);

        if (!anyCorrect) {
            avisos.add("Questão " + qref + ": nenhuma alternativa marcada como correta.");
        }
    }

    /**
     * Identificador da questão nos avisos, consistente entre o extrator de PDF e o persist:
     * o número real ("110") quando o código vem do PDF ({@code Q110}); o código do exame no
     * import JSON; ou o índice sequencial como último recurso.
     */
    private String questionRef(String code, int index) {
        if (code != null) {
            Matcher m = QNUM.matcher(code);
            if (m.find()) return m.group(1);
            if (!code.isBlank()) return code;
        }
        return String.valueOf(index);
    }

    // ── Imagens (R2) ────────────────────────────────────────────────────────────

    /**
     * Grava cada imagem válida no R2 sob {@code questions/<nome>} e registra/atualiza o asset.
     * Imagens inválidas (sem nome, acima de 5 MB, formato não suportado) são ignoradas com aviso.
     *
     * @return quantas imagens foram efetivamente gravadas.
     */
    private int persistImages(List<MultipartFile> images, UUID provaUploadId, List<String> avisos,
                              String jobId, int imgTotal, int imgOffset) {
        if (images == null || images.isEmpty()) return 0;
        int stored = 0;
        int processed = 0;
        for (MultipartFile img : images) {
            if (img == null || img.isEmpty()) continue;

            String name = sanitizeImageName(img.getOriginalFilename());
            byte[] bytes;
            try {
                bytes = img.getBytes();
            } catch (IOException e) {
                avisos.add("Falha ao ler a imagem \"" + name + "\" — ignorada.");
                continue;
            }
            if (storeImageBytes(name, bytes, provaUploadId, avisos)) stored++;
            processed++;
            importProgress.advance(jobId, "images", imgOffset + processed, imgTotal);
        }
        return stored;
    }

    /** Grava no R2 as imagens extraídas de um PDF (já em PNG); reusa a mesma validação/persistência. */
    private int persistExtractedImages(List<ExtractedImage> images, UUID provaUploadId, List<String> avisos,
                                       String jobId, int imgTotal, int imgOffset) {
        if (images == null || images.isEmpty()) return 0;
        int stored = 0;
        int processed = 0;
        for (ExtractedImage img : images) {
            if (storeImageBytes(sanitizeImageName(img.name()), img.bytes(), provaUploadId, avisos)) stored++;
            processed++;
            importProgress.advance(jobId, "images", imgOffset + processed, imgTotal);
        }
        return stored;
    }

    /** Conta quantos arquivos de imagem não são nulos/vazios (para o total de progresso). */
    private int countNonEmpty(List<MultipartFile> images) {
        if (images == null) return 0;
        int n = 0;
        for (MultipartFile img : images) {
            if (img != null && !img.isEmpty()) n++;
        }
        return n;
    }

    /**
     * Valida (nome, tamanho, magic bytes) e grava uma imagem no R2 sob {@code questions/<nome>},
     * registrando/atualizando o asset. Retorna {@code true} se foi gravada.
     */
    private boolean storeImageBytes(String name, byte[] bytes, UUID provaUploadId, List<String> avisos) {
        if (name == null || name.isBlank()) {
            avisos.add("Imagem sem nome de arquivo — ignorada.");
            return false;
        }
        if (bytes.length > R2StorageService.MAX_IMAGE_BYTES) {
            avisos.add("Imagem \"" + name + "\" acima de 5 MB — ignorada.");
            return false;
        }
        String contentType = ImageValidation.detectContentType(bytes);
        if (contentType == null) {
            avisos.add("Imagem \"" + name + "\" não é JPEG/PNG/WebP — ignorada.");
            return false;
        }
        String key = "questions/" + name;
        r2.put(key, bytes, contentType);
        upsertAsset(provaUploadId, key, contentType, bytes);
        return true;
    }

    /** Cria ou atualiza o registro de asset por storage_key (overwrite idempotente). */
    private void upsertAsset(UUID provaUploadId, String key, String contentType, byte[] bytes) {
        QuestionAsset asset = questionAssetRepository.findByStorageKey(key)
            .orElseGet(() -> {
                QuestionAsset a = new QuestionAsset();
                a.setId(UUID.randomUUID());
                a.setStorageKey(key);
                a.setCreatedAt(Instant.now());
                return a;
            });
        asset.setProvaUploadId(provaUploadId);
        asset.setContentType(contentType);
        asset.setSizeBytes(bytes.length);
        asset.setSha256(sha256(bytes));
        questionAssetRepository.save(asset);
    }

    /** Remove caminho (basename) e impede traversal; o statement referencia o arquivo por este nome. */
    private String sanitizeImageName(String original) {
        if (original == null) return "";
        String base = original.replaceAll(".*[/\\\\]", "").trim();
        return base.replace("..", "");
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception e) {
            return null;
        }
    }

    private ProvaUpload newUpload(UUID examId, String fileName, String fileType, String examName,
                                  int questions, int images, String status, String uploadedBy, String error) {
        Instant now = Instant.now();
        ProvaUpload u = new ProvaUpload();
        u.setUploadId(UUID.randomUUID());
        u.setExamId(examId);
        u.setFileName(fileName);
        u.setFileType(fileType);
        u.setExamName(examName);
        u.setQuestionsDetected(questions);
        u.setImagesDetected(images);
        u.setStatus(status);
        u.setUploadedBy(uploadedBy);
        u.setErrorMessage(error);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        return u;
    }

    // ── Conversões ────────────────────────────────────────────────────────────

    private Set<String> cleanTags(List<String> tags) {
        if (tags == null) return new HashSet<>();
        Set<String> out = new HashSet<>();
        for (String t : tags) {
            if (t != null && !t.isBlank()) out.add(t.trim());
        }
        return out;
    }

    /** Normaliza os pares chave-valor: descarta chave em branco, faz trim e dedup (last-wins). */
    private Map<String, String> cleanMetadata(List<MetaEntryDto> entries) {
        Map<String, String> out = new LinkedHashMap<>();
        if (entries == null) return out;
        for (MetaEntryDto e : entries) {
            if (e == null || e.key() == null || e.key().isBlank()) continue;
            String key = e.key().trim();
            String value = e.value() == null ? "" : e.value().trim();
            out.put(key, value); // last-wins em chave repetida
        }
        return out;
    }

    /** Converte o mapa de metadados em lista de DTOs para a resposta. */
    private List<MetaEntryDto> toMetaList(Map<String, String> metadata) {
        if (metadata == null || metadata.isEmpty()) return List.of();
        return metadata.entrySet().stream()
            .map(e -> new MetaEntryDto(e.getKey(), e.getValue()))
            .toList();
    }

    private String normalizeLanguage(String raw) {
        if (raw == null) return "pt_br";
        String l = raw.trim().toLowerCase(Locale.ROOT);
        return VALID_LANGUAGES.contains(l) ? l : "pt_br";
    }

    private String normalizeType(String raw) {
        if (raw == null) return "single";
        String t = raw.trim().toLowerCase(Locale.ROOT);
        return VALID_TYPES.contains(t) ? t : "single";
    }

    /** Aceita EASY/MEDIUM/HARD direto ou Fácil/Média/Difícil; default MEDIUM. */
    private String mapDifficulty(String raw) {
        if (raw == null || raw.isBlank()) return "MEDIUM";
        String d = stripAccents(raw.trim().toLowerCase(Locale.ROOT));
        if (d.startsWith("facil") || d.equals("easy")) return "EASY";
        if (d.startsWith("dificil") || d.equals("hard")) return "HARD";
        return "MEDIUM";
    }

    private String letterLabel(int index) {
        return index < 26 ? String.valueOf((char) ('A' + index)) : String.valueOf(index + 1);
    }

    private String shortId() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(0, dot) : fileName;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private String blankToDefault(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }

    private String stripAccents(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
