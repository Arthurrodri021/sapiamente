package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminRoletaDtos.*;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.roleta.RoletaService;
import com.platform.modules.roleta.SubjectArea;
import com.platform.modules.roleta.entity.RoletaTrilha;
import com.platform.modules.roleta.entity.RoletaSubjectOverride;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.modules.roleta.repository.RoletaTrilhaRepository;
import com.platform.modules.roleta.repository.RoletaSubjectOverrideRepository;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Administração das roletas curadas (somente ADMIN): CRUD, picker de questões e métricas. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRoletaService {

    private static final int PICKER_LIMIT = 40;

    private final RoletaTrilhaRepository trilhaRepository;
    private final QuestionRepository questionRepository;
    private final RoletaSessionRepository sessionRepository;
    private final RoletaSubjectOverrideRepository subjectOverrideRepository;

    // ── Listagem / detalhe ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RoletaTrilhaResponse> list() {
        List<RoletaTrilhaResponse> out = new ArrayList<>();
        // Roletas curadas (editáveis).
        trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()
            .forEach(t -> out.add(toResponse(t)));
        // Trilhas por disciplina (automáticas — só leitura), para o admin ver o que já existe.
        out.addAll(subjectTrilhaRows());
        return out;
    }

    /** Trilhas virtuais derivadas do subject das questões (as "roletas já existentes"), com overrides. */
    private List<RoletaTrilhaResponse> subjectTrilhaRows() {
        Map<String, RoletaSubjectOverride> overrides = new HashMap<>();
        subjectOverrideRepository.findAll().forEach(o -> overrides.put(o.getSubject(), o));

        List<RoletaTrilhaResponse> rows = new ArrayList<>();
        for (String subject : questionRepository.findDistinctSubjects()) {
            if (subject == null || subject.isBlank()) continue;
            long total = questionRepository.countBySubject(subject); // só escolha única
            if (total == 0) continue;
            String[] meta = RoletaService.subjectMeta(subject);
            var area = SubjectArea.resolve(subject);

            RoletaSubjectOverride ov = overrides.get(subject);
            String name = meta[0], desc = meta[1], emoji = meta[2], planGate = RoletaTrilha.GATE_FREE;
            if (ov != null) {
                if (ov.getName() != null && !ov.getName().isBlank()) name = ov.getName();
                if (ov.getEmoji() != null && !ov.getEmoji().isBlank()) emoji = ov.getEmoji();
                if (ov.getDescription() != null && !ov.getDescription().isBlank()) desc = ov.getDescription();
                if (ov.getPlanGate() != null) planGate = ov.getPlanGate();
            }
            rows.add(new RoletaTrilhaResponse(
                subject, name, emoji, desc, area != null ? area.name() : "",
                planGate, "SUBJECT", true, 0,
                List.of(), List.of(), total, false, ov != null));
        }
        return rows;
    }

    // ── Override de trilha por disciplina ───────────────────────────────────────

    @Transactional
    public void upsertSubjectOverride(UpsertSubjectOverrideRequest req) {
        String subject = req.subject().trim();
        RoletaSubjectOverride ov = subjectOverrideRepository.findById(subject)
            .orElseGet(() -> RoletaSubjectOverride.builder().subject(subject).build());
        ov.setName(blankToNull(req.name()));
        ov.setEmoji(blankToNull(req.emoji()));
        ov.setDescription(blankToNull(req.description()));
        ov.setPlanGate(req.planGate());
        ov.setUpdatedAt(java.time.Instant.now());
        subjectOverrideRepository.save(ov);
        log.info("event=admin_roleta_subject_override subject={} gate={}", subject, req.planGate());
    }

    @Transactional
    public void resetSubjectOverride(String subject) {
        subjectOverrideRepository.findById(subject.trim())
            .ifPresent(ov -> {
                subjectOverrideRepository.delete(ov);
                log.info("event=admin_roleta_subject_reset subject={}", subject);
            });
    }

    // ── Criar / editar / remover ────────────────────────────────────────────────

    @Transactional
    public RoletaTrilhaResponse create(CreateRoletaTrilhaRequest req) {
        Set<String> tags = cleanTags(req.tags());
        Set<UUID> questionIds = resolveQuestionIds(req.selectionMode(), req.questionIds());
        validateSelection(req.selectionMode(), tags, questionIds);

        int nextPos = trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc().stream()
            .mapToInt(RoletaTrilha::getPosition).max().orElse(-1) + 1;

        RoletaTrilha t = RoletaTrilha.builder()
            .name(req.name().trim())
            .emoji(blankToDefault(req.emoji(), "📖"))
            .description(blankToNull(req.description()))
            .area(blankToNull(req.area()))
            .planGate(req.planGate())
            .selectionMode(req.selectionMode())
            .tags(tags)
            .questionIds(questionIds)
            .active(req.active() == null || req.active())
            .position(nextPos)
            .build();
        trilhaRepository.save(t);
        log.info("event=admin_roleta_created id={} name={} gate={} mode={}",
            t.getId(), t.getName(), t.getPlanGate(), t.getSelectionMode());
        return toResponse(t);
    }

    @Transactional
    public RoletaTrilhaResponse update(UUID id, UpdateRoletaTrilhaRequest req) {
        RoletaTrilha t = trilhaRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Roleta"));
        Set<String> tags = cleanTags(req.tags());
        Set<UUID> questionIds = resolveQuestionIds(req.selectionMode(), req.questionIds());
        validateSelection(req.selectionMode(), tags, questionIds);

        t.setName(req.name().trim());
        t.setEmoji(blankToDefault(req.emoji(), "📖"));
        t.setDescription(blankToNull(req.description()));
        t.setArea(blankToNull(req.area()));
        t.setPlanGate(req.planGate());
        t.setSelectionMode(req.selectionMode());
        t.setTags(tags);
        t.setQuestionIds(questionIds);
        if (req.active() != null) t.setActive(req.active());
        if (req.position() != null) t.setPosition(req.position());
        t.setUpdatedAt(Instant.now());
        trilhaRepository.save(t);
        log.info("event=admin_roleta_updated id={}", id);
        return toResponse(t);
    }

    @Transactional
    public void delete(UUID id) {
        RoletaTrilha t = trilhaRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Roleta"));
        trilhaRepository.delete(t);
        log.info("event=admin_roleta_deleted id={}", id);
    }

    // ── Picker de questões ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RoletaQuestionSearchItem> searchQuestions(String subject, String tag, String q) {
        String s = subject == null ? "" : subject.trim();
        String tg = tag == null ? "" : tag.trim();
        String query = q == null ? "" : q.trim();
        return questionRepository.searchSingleChoiceForPicker(s, tg, query).stream()
            .limit(PICKER_LIMIT)
            .map(this::toSearchItem)
            .toList();
    }

    // ── Métricas (jogadas por roleta) ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RoletaMetricsResponse> metrics() {
        Map<String, long[]> counts = new HashMap<>();   // trilhaId → [total, distinctUsers, finished]
        Map<String, Double> avg = new HashMap<>();
        for (Object[] r : sessionRepository.aggregateMetricsByTrilha()) {
            String trilhaId = (String) r[0];
            counts.put(trilhaId, new long[]{
                ((Number) r[1]).longValue(), ((Number) r[2]).longValue(), ((Number) r[3]).longValue()});
            avg.put(trilhaId, r[4] == null ? null : ((Number) r[4]).doubleValue());
        }

        List<RoletaMetricsResponse> out = new ArrayList<>();
        // Roletas curadas.
        for (RoletaTrilha t : trilhaRepository.findAllByOrderByPositionAscCreatedAtAsc()) {
            out.add(metricRow(t.getId().toString(), t.getName(), t.getPlanGate(), t.isActive(), counts, avg));
        }
        // Trilhas por disciplina (as jogadas ficam com trilha_id = nome da disciplina).
        for (String subject : questionRepository.findDistinctSubjects()) {
            if (subject == null || subject.isBlank()) continue;
            if (questionRepository.countBySubject(subject) == 0) continue;
            out.add(metricRow(subject, RoletaService.subjectMeta(subject)[0], "FREE", true, counts, avg));
        }
        return out;
    }

    private RoletaMetricsResponse metricRow(String key, String name, String planGate, boolean active,
                                            Map<String, long[]> counts, Map<String, Double> avg) {
        long[] c = counts.getOrDefault(key, new long[]{0, 0, 0});
        Double a = avg.get(key);
        return new RoletaMetricsResponse(key, name, planGate, active,
            c[0], c[1], c[2], a == null ? null : Math.round(a * 100.0) / 100.0);
    }

    // ── Helpers ─────────────────────────────────────────────────────────────────

    private Set<UUID> resolveQuestionIds(String mode, List<String> raw) {
        if (!RoletaTrilha.MODE_QUESTIONS.equals(mode) || raw == null) return new LinkedHashSet<>();
        Set<UUID> ids = new LinkedHashSet<>();
        for (String s : raw) {
            if (s == null || s.isBlank()) continue;
            try {
                ids.add(UUID.fromString(s.trim()));
            } catch (IllegalArgumentException e) {
                throw BusinessException.badRequest("Id de questão inválido: " + s);
            }
        }
        return ids;
    }

    private void validateSelection(String mode, Set<String> tags, Set<UUID> questionIds) {
        if (RoletaTrilha.MODE_TAGS.equals(mode)) {
            if (tags.isEmpty()) {
                throw BusinessException.badRequest("Informe ao menos uma tag para a roleta por tags.");
            }
        } else { // QUESTIONS
            if (questionIds.isEmpty()) {
                throw BusinessException.badRequest("Selecione ao menos uma questão para a roleta por questões.");
            }
            List<Question> found = questionRepository.findAllById(questionIds);
            if (found.size() != questionIds.size()) {
                throw BusinessException.badRequest("Alguma questão selecionada não existe.");
            }
            boolean anyMultiple = found.stream().anyMatch(q -> "multiple".equals(q.getQuestionType()));
            if (anyMultiple) {
                throw BusinessException.badRequest("A roleta não aceita questões de múltipla escolha.");
            }
        }
    }

    private Set<String> cleanTags(List<String> tags) {
        Set<String> out = new LinkedHashSet<>();
        if (tags == null) return out;
        for (String t : tags) {
            if (t != null && !t.isBlank()) out.add(t.trim());
        }
        return out;
    }

    private RoletaTrilhaResponse toResponse(RoletaTrilha t) {
        List<QuestionRef> questions = t.getQuestionIds().isEmpty()
            ? List.of()
            : questionRepository.findAllById(t.getQuestionIds()).stream()
                .map(q -> new QuestionRef(q.getQuestionId().toString(), q.getQuestionCode(),
                    q.getSubject(), q.getDifficulty(), preview(q.getStatement())))
                .toList();
        long count = RoletaTrilha.MODE_QUESTIONS.equals(t.getSelectionMode())
            ? t.getQuestionIds().size()
            : questions.size(); // por tags, a contagem é resolvida no player; aqui exibe 0/qtd escolhida
        return new RoletaTrilhaResponse(
            t.getId().toString(), t.getName(), t.getEmoji(), t.getDescription(),
            t.getArea() != null ? t.getArea() : "", t.getPlanGate(), t.getSelectionMode(),
            t.isActive(), t.getPosition(), new ArrayList<>(t.getTags()), questions, count, true, false);
    }

    private RoletaQuestionSearchItem toSearchItem(Question q) {
        return new RoletaQuestionSearchItem(
            q.getQuestionId().toString(), q.getQuestionCode(), q.getSubject(),
            q.getDifficulty(), new ArrayList<>(q.getTags()), preview(q.getStatement()));
    }

    private String preview(String statement) {
        if (statement == null) return "";
        String s = statement.replaceAll("\\|[^|]*\\|", " ").replaceAll("\\s+", " ").trim();
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private String blankToDefault(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }
}
