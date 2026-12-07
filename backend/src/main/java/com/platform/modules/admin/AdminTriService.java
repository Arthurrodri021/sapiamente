package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminTriDtos.*;
import com.platform.modules.exams.entity.ExamAreaEquating;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionTriParam;
import com.platform.modules.exams.repository.ExamAreaEquatingRepository;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.exams.repository.QuestionTriParamRepository;
import com.platform.modules.exams.scoring.tri.ItemStatus;
import com.platform.modules.exams.scoring.tri.MicrodadosTriParser;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Import de parâmetros TRI dos microdados do INEP (TRI_REGRAS §9.3). Casa {@code CO_ITEM} com o
 * campo {@code co_item} da questão (fallback: {@code question_code}, para provas antigas) e grava
 * {@code question_tri_params}, classificando o status (CALIBRATED/NOT_CALIBRATED/ANNULLED) com as
 * validações da regra (a&gt;0, 0≤c&lt;1).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminTriService {

    /** Áreas válidas do ENEM para os coeficientes de equalização. */
    private static final Set<String> VALID_AREAS = Set.of("LC", "CH", "CN", "MT");

    private final QuestionRepository questionRepository;
    private final QuestionTriParamRepository triParamRepository;
    private final ExamRepository examRepository;
    private final ExamAreaEquatingRepository equatingRepository;
    private final QuestionDifficultyService difficultyService;

    @Transactional(readOnly = true)
    public TriSummaryResponse summary() {
        return new TriSummaryResponse(
            triParamRepository.countByStatus(ItemStatus.CALIBRATED.name()),
            triParamRepository.countByStatus(ItemStatus.ANNULLED.name()),
            triParamRepository.countByStatus(ItemStatus.NOT_CALIBRATED.name())
        );
    }

    @Transactional
    public TriImportResponse importMicrodata(MultipartFile file, Double dScale, String source) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("Envie o CSV de itens dos microdados");
        }
        // Os NU_PARAM publicados nos microdados do INEP estão na métrica D=1.0 (validado empiricamente
        // contra a nota oficial: r(D=1.0) ≈ 0,998). Default 1.0 quando não informado.
        double d = dScale != null && dScale > 0 ? dScale : 1.0;
        String src = (source != null && !source.isBlank()) ? source.trim() : ("microdados:" + file.getOriginalFilename());

        List<MicrodadosTriParser.Row> rows;
        try {
            rows = new MicrodadosTriParser().parse(file.getInputStream());
        } catch (IOException e) {
            throw BusinessException.badRequest("Falha ao ler o CSV: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest(e.getMessage());
        }

        // Casa CO_ITEM -> Question em lote. Preferência pelo campo co_item (novo fluxo, que preserva
        // o questionCode original); fallback para question_code (provas antigas, importadas com
        // question_code = CO_ITEM antes do campo co_item existir).
        List<String> codes = rows.stream().map(MicrodadosTriParser.Row::itemCode).distinct().toList();
        Map<String, Question> byCode = new LinkedHashMap<>();
        // Fallback primeiro; co_item por último para ter precedência ao sobrescrever a mesma chave.
        for (Question q : questionRepository.findByQuestionCodeIn(codes)) {
            byCode.put(q.getQuestionCode(), q);
        }
        for (Question q : questionRepository.findByCoItemIn(codes)) {
            if (q.getCoItem() != null) byCode.put(q.getCoItem(), q);
        }

        // Pré-carrega os params existentes das questões casadas (upsert).
        List<UUID> matchedQuestionIds = byCode.values().stream().map(Question::getQuestionId).toList();
        Map<UUID, QuestionTriParam> existing = triParamRepository.findByQuestionIdIn(matchedQuestionIds).stream()
            .collect(Collectors.toMap(QuestionTriParam::getQuestionId, Function.identity()));

        int matched = 0, unmatched = 0, calibrated = 0, annulled = 0, invalid = 0;
        List<String> sampleUnmatched = new ArrayList<>();

        // Um mesmo CO_ITEM aparece em VÁRIOS cadernos (CO_PROVA) do CSV — processa cada item uma
        // única vez; senão o 2º INSERT do mesmo question_id viola a unicidade (question_tri_params).
        Map<String, MicrodadosTriParser.Row> uniqueRows = new LinkedHashMap<>();
        for (MicrodadosTriParser.Row row : rows) uniqueRows.putIfAbsent(row.itemCode(), row);

        for (MicrodadosTriParser.Row row : uniqueRows.values()) {
            Question q = byCode.get(row.itemCode());
            if (q == null) {
                unmatched++;
                if (sampleUnmatched.size() < 20) sampleUnmatched.add(row.itemCode());
                continue;
            }
            matched++;

            // if/else na String (classify já devolve o name()) em vez de switch de enum: o switch-map
            // gera uma inner class sintética (AdminTriService$1) carregada tardiamente — se target/classes
            // fica incompleto (compile sob o spring-boot:run no Windows), dá NoClassDefFoundError aqui.
            String status = classify(row);
            if (ItemStatus.CALIBRATED.name().equals(status)) calibrated++;
            else if (ItemStatus.ANNULLED.name().equals(status)) annulled++;
            else invalid++;

            QuestionTriParam param = existing.getOrDefault(q.getQuestionId(),
                QuestionTriParam.builder().questionId(q.getQuestionId()).build());
            param.setA(row.a());
            param.setB(row.b());
            param.setC(row.c());
            param.setDScale(d);
            param.setArea(row.area());
            param.setStatus(status);
            param.setSource(src);
            triParamRepository.save(param);
        }

        log.info("event=tri_import_done file={} totalRows={} matched={} unmatched={} calibrated={} annulled={} invalid={} D={}",
            file.getOriginalFilename(), rows.size(), matched, unmatched, calibrated, annulled, invalid, d);

        // Parâmetros novos mudam os terços por área → reclassifica a dificuldade do acervo.
        if (matched > 0) difficultyService.recalculateFromTri();

        return new TriImportResponse(rows.size(), matched, unmatched, calibrated, annulled, invalid, sampleUnmatched);
    }

    /**
     * Importa os coeficientes de equalização (gerados offline) de uma prova. CSV pequeno com
     * cabeçalho: {@code area;slope;intercept;r;rmse;n} (separador ; ou , ; decimal com ponto).
     * Faz upsert por (exam, área). Áreas fora de LC/CH/CN/MT viram aviso e são ignoradas.
     */
    @Transactional
    public EquatingImportResponse importEquating(String examIdRaw, MultipartFile file) {
        if (examIdRaw == null || examIdRaw.isBlank()) {
            throw BusinessException.badRequest("Informe a prova (examId) para os coeficientes");
        }
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("Envie o CSV de coeficientes de equalização");
        }
        UUID examId;
        try {
            examId = UUID.fromString(examIdRaw.trim());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("examId inválido");
        }
        if (!examRepository.existsById(examId)) {
            throw BusinessException.notFound("Prova não encontrada");
        }

        List<EquatingRow> imported = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, ExamAreaEquating> existing = equatingRepository.findByExamId(examId).stream()
            .collect(Collectors.toMap(eq -> eq.getArea().toUpperCase(), Function.identity(), (a, b) -> a));

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw BusinessException.badRequest("CSV vazio");
            }
            String sep = headerLine.contains(";") ? ";" : ",";
            Map<String, Integer> col = new java.util.HashMap<>();
            String[] h = headerLine.split(java.util.regex.Pattern.quote(sep), -1);
            for (int i = 0; i < h.length; i++) col.put(h[i].trim().toLowerCase().replace("﻿", ""), i);
            requireCol(col, "area");
            requireCol(col, "slope");
            requireCol(col, "intercept");

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] f = line.split(java.util.regex.Pattern.quote(sep), -1);
                String area = cell(f, col, "area");
                if (area == null || area.isBlank()) continue;
                area = area.trim().toUpperCase();
                if (!VALID_AREAS.contains(area)) {
                    warnings.add("Área ignorada (fora de LC/CH/CN/MT): " + area);
                    continue;
                }
                Double slope = num(cell(f, col, "slope"));
                Double intercept = num(cell(f, col, "intercept"));
                if (slope == null || intercept == null) {
                    warnings.add("Linha da área " + area + " sem slope/intercept válido — ignorada");
                    continue;
                }
                ExamAreaEquating eq = existing.getOrDefault(area,
                    ExamAreaEquating.builder().examId(examId).area(area).build());
                eq.setSlope(slope);
                eq.setIntercept(intercept);
                eq.setR(num(cell(f, col, "r")));
                eq.setRmse(num(cell(f, col, "rmse")));
                Double n = num(cell(f, col, "n") != null ? cell(f, col, "n") : cell(f, col, "n_sample"));
                eq.setNSample(n == null ? null : (int) Math.round(n));
                eq.setSource(strip(file.getOriginalFilename()));
                equatingRepository.save(eq);
                existing.put(area, eq);
                imported.add(new EquatingRow(area, slope, intercept, eq.getR(), eq.getRmse(), eq.getNSample()));
            }
        } catch (IOException e) {
            throw BusinessException.badRequest("Falha ao ler o CSV: " + e.getMessage());
        }

        log.info("event=tri_equating_import examId={} file={} imported={} warnings={}",
            examId, file.getOriginalFilename(), imported.size(), warnings.size());
        return new EquatingImportResponse(examId.toString(), imported.size(), imported, warnings);
    }

    private void requireCol(Map<String, Integer> col, String name) {
        if (!col.containsKey(name)) {
            throw BusinessException.badRequest("Coluna obrigatória ausente no CSV de equalização: " + name);
        }
    }

    private String cell(String[] f, Map<String, Integer> col, String name) {
        Integer idx = col.get(name);
        if (idx == null || idx >= f.length) return null;
        String v = f[idx];
        return v == null ? null : v.trim();
    }

    private Double num(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Double.parseDouble(raw.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String strip(String name) {
        return name == null ? null : name.replaceAll("\\.(csv|txt)$", "");
    }

    /** Regras de status (TRI_REGRAS §2.2): anulado pelo órgão → ANNULLED; a,b,c válidos → CALIBRATED; senão NOT_CALIBRATED. */
    private String classify(MicrodadosTriParser.Row row) {
        if (row.annulled()) {
            return ItemStatus.ANNULLED.name();
        }
        boolean valid = row.a() != null && row.b() != null && row.c() != null
            && row.a() > 0 && row.c() >= 0 && row.c() < 1;
        return valid ? ItemStatus.CALIBRATED.name() : ItemStatus.NOT_CALIBRATED.name();
    }
}
