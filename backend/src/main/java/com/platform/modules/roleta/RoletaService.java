package com.platform.modules.roleta;

import com.platform.shared.service.StudyStreakService;
import com.platform.config.RoletaConfig;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.review.ReviewService;
import com.platform.modules.exams.entity.Question;
import com.platform.modules.exams.entity.QuestionOption;
import com.platform.modules.exams.entity.Exam;
import com.platform.modules.exams.repository.ExamRepository;
import com.platform.modules.exams.repository.QuestionOptionRepository;
import com.platform.modules.exams.repository.QuestionRepository;
import com.platform.modules.profile.UserPreferences;
import com.platform.modules.profile.UserPreferencesRepository;
import com.platform.modules.sections.StudySection;
import com.platform.modules.roleta.dto.*;
import com.platform.modules.roleta.entity.RoletaSession;
import com.platform.modules.roleta.entity.RoletaSessionAnswer;
import com.platform.modules.roleta.entity.RoletaTrilha;
import com.platform.modules.roleta.entity.RoletaSubjectOverride;
import com.platform.modules.roleta.repository.RoletaSessionAnswerRepository;
import com.platform.modules.roleta.repository.RoletaSessionRepository;
import com.platform.modules.roleta.repository.RoletaTrilhaRepository;
import com.platform.modules.roleta.repository.RoletaSubjectOverrideRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.coins.CoinService;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.hearts.HeartsStatus;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.AchievementEngine;
import com.platform.shared.service.TrailService;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoletaService {

    private final RoletaConfig roletaConfig;
    private final RoletaSessionRepository sessionRepository;
    private final RoletaSessionAnswerRepository answerRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final XpService xpService;
    private final TrailService trailService;
    private final CoinService coinService;
    private final SettingsService settingsService;
    private final HeartsService heartsService;
    private final AchievementEngine achievementEngine;
    private final UserPreferencesRepository userPreferencesRepository;
    private final RoletaTrilhaRepository roletaTrilhaRepository;
    private final RoletaSubjectOverrideRepository subjectOverrideRepository;
    private final ChallengeProgressService challengeProgressService;
    private final ReviewService reviewService;
    private final com.platform.modules.powerup.PowerUpService powerUpService;
    private final StudyStreakService studyStreakService;

    /** Prefixo do id de uma Trilha Infinita: "infinita:<EXAM_TYPE>" (ex.: "infinita:ENEM").
     *  Não é UUID (resolveManagedTrilha ignora) nem um subject — é tratado à parte. */
    public static final String INFINITA_PREFIX = "infinita:";

    /**
     * Tamanho máximo do lote de questões devolvido por chamada a getQuestionsForTrilha.
     * Antes, o endpoint despejava TODA a disciplina/família de prova (ou até todo o acervo,
     * na Trilha Infinita) numa única resposta — bastava abrir o painel de rede do navegador
     * para extrair o banco de questões inteiro. Agora o servidor embaralha e corta em um lote
     * pequeno, excluindo o que o cliente já respondeu (usedQuestionIds da sessão); o frontend
     * busca um novo lote quando o atual se esgota, mantendo a sessão longa sem nunca expor
     * mais que um punhado de questões por resposta HTTP.
     */
    private static final int QUESTIONS_BATCH_SIZE = 40;

    /** Teto do bônus de XP por sequência de acertos na Trilha. */
    private static final int STREAK_BONUS_CAP = 20;

    private static final Map<String, String[]> TRILHA_META = Map.of(
        "Linguagens, Códigos e suas Tecnologias",
            new String[]{"Linguagens", "Interpretação de texto, literatura e língua estrangeira", "📚"},
        "Ciências Humanas e suas Tecnologias",
            new String[]{"Ciências Humanas", "História, Geografia, Filosofia e Sociologia", "🌍"}
    );

    /** Meta de exibição {name, descrição, emoji} de uma trilha por disciplina (fonte única, reusada no admin). */
    public static String[] subjectMeta(String subject) {
        return TRILHA_META.getOrDefault(subject,
            new String[]{subject, "Questões desta disciplina", "📖"});
    }

    public RoletaConfigResponse getConfig() {
        return new RoletaConfigResponse(
            roletaConfig.isLivesGate(),
            roletaConfig.getMaxLives(),
            roletaConfig.getAdFreq(),
            roletaConfig.getAdaptTrigger(),
            roletaConfig.getRegenSec(),
            settingsService.getBool(SettingKeys.ROLETA_FILTERS_PREMIUM_ONLY, true),
            heartsService.buySingleCost(),
            heartsService.buyPackCost(),
            heartsService.buyPackSize()
        );
    }

    /**
     * Compra de corações com moedas (somente Free). Debita o custo (402 se sem saldo)
     * e credita os corações (limitado ao máximo). Premium não precisa comprar.
     */
    @Transactional
    public HeartsResponse buyHearts(String userEmail, String pack) {
        User user = findUser(userEmail);
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        if (heartsService.status(user.getId(), progress).premium()) {
            throw BusinessException.badRequest("Seu plano já tem corações ilimitados.");
        }

        int quantity;
        int cost;
        if ("pack".equalsIgnoreCase(pack)) {
            quantity = heartsService.buyPackSize();
            cost = heartsService.buyPackCost();
        } else if ("single".equalsIgnoreCase(pack)) {
            quantity = 1;
            cost = heartsService.buySingleCost();
        } else {
            throw BusinessException.badRequest("Pacote de corações inválido.");
        }

        coinService.debit(progress, cost, CoinService.TYPE_HEARTS_PURCHASE, "hearts:" + pack);
        HeartsStatus hs = heartsService.addPurchased(user.getId(), progress, quantity);
        log.info("event=hearts_bought user_id={} pack={} cost={} lives={}",
            user.getId(), pack, cost, hs.lives());

        return new HeartsResponse(
            hs.lives(), hs.max(), hs.blocked(),
            hs.resetAt() != null ? hs.resetAt().toString() : null,
            hs.secondsToReset(), hs.premium()
        );
    }

    @Transactional(readOnly = true)
    public List<TrilhaItem> getTrilhas(String userEmail) {
        User user = findUser(userEmail);

        List<String> subjects = new ArrayList<>(questionRepository.findDistinctSubjects());
        List<TrilhaItem> result = new ArrayList<>();

        // Premium é necessário já no loop de disciplinas (o gate por override pode torná-las PREMIUM).
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        boolean premium = heartsService.status(user.getId(), progress).premium();

        // Desbloqueio por XP: a trilha na posição i (0-based) libera quando o XP total do usuário
        // (o mesmo XP que move a trilha de progresso) atinge o limiar i * unlockXpPerTrilha. Nas
        // trilhas travadas, a barra mostra o quanto de XP ainda falta para o próximo limiar.
        int userXp = progress.getXp();
        int unlockXpPerTrilha = settingsService.getInt(SettingKeys.ROLETA_UNLOCK_XP_PER_TRILHA, 100);

        // Overrides de trilha por disciplina (nome/emoji/descrição/gate customizados pelo admin).
        Map<String, RoletaSubjectOverride> overrides = new HashMap<>();
        for (RoletaSubjectOverride o : subjectOverrideRepository.findAll()) overrides.put(o.getSubject(), o);

        // Preferências (PD-3): a SEÇÃO escolhida ISOLA a trilha "main" — só entram as trilhas dessa
        // seção (Vestibular agrupa ENEM/FUVEST/…; OAB, Residência e Concurso têm as suas). Sem seção
        // (usuário pulou o onboarding) mostra tudo. A ÁREA preferida apenas prioriza a ordem dentro
        // da seção (a numeração/unlockXp do trail segue a ordem final).
        Optional<UserPreferences> prefsOpt = userPreferencesRepository.findById(user.getId());
        String preferredArea = prefsOpt.map(UserPreferences::getPreferredArea).orElse("");
        StudySection userSection = StudySection.resolve(
            prefsOpt.map(UserPreferences::getPreferredExamType).orElse(""));
        boolean hasArea = preferredArea != null && !preferredArea.isBlank();
        String prefArea = preferredArea == null ? "" : preferredArea;
        if (hasArea) {
            subjects.sort(Comparator.comparingInt(s -> {
                SubjectArea a = SubjectArea.resolve(s);
                return a != null && prefArea.equalsIgnoreCase(a.name()) ? 0 : 1;
            }));
        }

        int i = 0;
        for (String subject : subjects) {
            if (subject == null || subject.isBlank()) continue;
            String[] meta = subjectMeta(subject);
            long total = questionRepository.countBySubject(subject);
            // Disciplina só com questões de múltipla escolha não vira trilha (roleta = escolha única).
            if (total == 0) continue;
            List<String> examTypes = questionRepository.findDistinctExamTypesBySubject(subject);
            String section = StudySection.idFromExamTypes(examTypes);
            // Isolamento por seção: se o usuário tem seção, só entram as trilhas dessa seção. Não
            // incrementa i ao pular → a trilha da seção começa em 0 XP (posição 1), como uma jornada própria.
            if (userSection != null && !userSection.id().equals(section)) continue;
            long answered = answerRepository.countDistinctQuestionsForUserAndTrilha(user.getId(), subject);
            double progressPct = total > 0 ? Math.min(100.0, (double) answered / total * 100.0) : 0.0;
            // requiredLevel mantém a posição (1-based) por compatibilidade; o lock agora é por XP.
            int requiredLevel = i + 1;
            int unlockXp = i * unlockXpPerTrilha;
            boolean locked = userXp < unlockXp;
            int xpToUnlock = Math.max(0, unlockXp - userXp);
            boolean hasActive = sessionRepository
                .findByUserIdAndTrilhaIdAndStatus(user.getId(), subject, "IN_PROGRESS")
                .isPresent();
            long[] diff = diffCounts(subject); // [easy, medium, hard]
            SubjectArea area = SubjectArea.resolve(subject);
            String areaStr = area != null ? area.name() : "";

            // Aplica o override (se houver): nome/emoji/descrição e gate FREE|PREMIUM.
            RoletaSubjectOverride ov = overrides.get(subject);
            String name = meta[0], desc = meta[1], emoji = meta[2];
            String planGate = RoletaTrilha.GATE_FREE;
            if (ov != null) {
                if (ov.getName() != null && !ov.getName().isBlank()) name = ov.getName();
                if (ov.getEmoji() != null && !ov.getEmoji().isBlank()) emoji = ov.getEmoji();
                if (ov.getDescription() != null && !ov.getDescription().isBlank()) desc = ov.getDescription();
                if (ov.getPlanGate() != null) planGate = ov.getPlanGate();
            }
            boolean premiumLocked = RoletaTrilha.GATE_PREMIUM.equals(planGate) && !premium;

            result.add(new TrilhaItem(subject, name, desc, emoji, total, progressPct,
                requiredLevel, locked, hasActive, areaStr, examTypes, diff[0], diff[1], diff[2],
                planGate, premiumLocked, unlockXp, xpToUnlock, section, false));
            i++;
        }

        // Roletas curadas pelo admin (coexistem): não entram no contador de posição do trail
        // (requiredLevel=0, locked=false) — o gate delas é por plano (FREE|PREMIUM), não por trilha.
        // Isolamento: roleta com seção definida só aparece na sua seção; sem seção (geral) sempre aparece.
        for (RoletaTrilha t : roletaTrilhaRepository.findByActiveTrueOrderByPositionAsc()) {
            TrilhaItem item = toManagedTrilhaItem(t, user.getId(), premium);
            if (userSection != null && item.section() != null && !item.section().isBlank()
                && !userSection.id().equals(item.section())) continue;
            result.add(item);
        }

        // Trilha Infinita: uma por FAMÍLIA de prova (ENEM, FUVEST, ...), com TODAS as questões daquele
        // tipo — todas as matérias e dificuldades. Sempre liberada (fora do gate de XP), símbolo ∞.
        // Prepend para aparecerem no topo da seleção. Isolamento por seção igual às demais.
        List<TrilhaItem> infinitas = new ArrayList<>();
        for (String examType : questionRepository.findDistinctExamTypes()) {
            if (examType == null || examType.isBlank()) continue;
            String section = StudySection.idFromExamTypes(List.of(examType));
            if (userSection != null && !userSection.id().equals(section)) continue;
            long total = questionRepository.countByExamType(examType);
            if (total == 0) continue;
            String id = INFINITA_PREFIX + examType;
            long[] diff = diffCountsByExamType(examType); // [easy, medium, hard]
            long answered = answerRepository.countDistinctQuestionsForUserAndTrilha(user.getId(), id);
            double progressPct = Math.min(100.0, (double) answered / total * 100.0);
            boolean hasActive = sessionRepository
                .findByUserIdAndTrilhaIdAndStatus(user.getId(), id, "IN_PROGRESS").isPresent();
            infinitas.add(new TrilhaItem(
                id, "Trilha Infinita",
                "Todas as questões de " + examType + " — todas as matérias e dificuldades",
                "∞", total, progressPct, 0, false, hasActive, "", List.of(examType),
                diff[0], diff[1], diff[2], RoletaTrilha.GATE_FREE, false, 0, 0, section, true));
        }
        result.addAll(0, infinitas);

        return result;
    }

    /** Soma as questões por dificuldade de um tipo de prova em [easy, medium, hard] (default MEDIUM). */
    private long[] diffCountsByExamType(String examType) {
        long[] counts = new long[3]; // 0=EASY, 1=MEDIUM, 2=HARD
        for (Object[] row : questionRepository.countDifficultiesByExamType(examType)) {
            String d = row[0] != null ? row[0].toString().trim().toUpperCase() : "MEDIUM";
            long c = ((Number) row[1]).longValue();
            switch (d) {
                case "EASY" -> counts[0] += c;
                case "HARD" -> counts[2] += c;
                default -> counts[1] += c;
            }
        }
        return counts;
    }

    /** Monta o TrilhaItem de uma roleta gerenciada, resolvendo o conjunto de questões. */
    private TrilhaItem toManagedTrilhaItem(RoletaTrilha t, UUID userId, boolean premium) {
        String id = t.getId().toString();
        List<Question> questions = resolveManagedQuestions(t);
        long total = questions.size();

        long[] diff = new long[3]; // 0=EASY, 1=MEDIUM, 2=HARD
        Set<UUID> examIds = new HashSet<>();
        for (Question q : questions) {
            String d = q.getDifficulty() != null ? q.getDifficulty().trim().toUpperCase() : "MEDIUM";
            switch (d) {
                case "EASY" -> diff[0]++;
                case "HARD" -> diff[2]++;
                default -> diff[1]++;
            }
            if (q.getExamId() != null) examIds.add(q.getExamId());
        }

        List<String> examTypes = examIds.isEmpty() ? List.of() : examRepository.findAllById(examIds).stream()
            .map(Exam::getExamType).filter(et -> et != null && !et.isBlank()).distinct().sorted().toList();

        // Área: usa a definida no admin; se vazia, deriva da primeira questão com subject classificável.
        String areaStr = t.getArea() != null ? t.getArea() : "";
        if (areaStr.isBlank()) {
            for (Question q : questions) {
                SubjectArea a = SubjectArea.resolve(q.getSubject());
                if (a != null) { areaStr = a.name(); break; }
            }
        }

        long answered = answerRepository.countDistinctQuestionsForUserAndTrilha(userId, id);
        double progressPct = total > 0 ? Math.min(100.0, (double) answered / total * 100.0) : 0.0;
        boolean hasActive = sessionRepository
            .findByUserIdAndTrilhaIdAndStatus(userId, id, "IN_PROGRESS").isPresent();
        boolean premiumLocked = RoletaTrilha.GATE_PREMIUM.equals(t.getPlanGate()) && !premium;

        return new TrilhaItem(id, t.getName(),
            t.getDescription() != null ? t.getDescription() : "",
            t.getEmoji() != null ? t.getEmoji() : "📖",
            total, progressPct, 0, false, hasActive, areaStr, examTypes,
            diff[0], diff[1], diff[2], t.getPlanGate(), premiumLocked, 0, 0,
            StudySection.idFromExamTypes(examTypes), false);
    }

    /** Se o trilhaId for um UUID de roleta gerenciada existente, retorna-a; senão, vazio (é um subject). */
    private Optional<RoletaTrilha> resolveManagedTrilha(String trilhaId) {
        if (trilhaId == null) return Optional.empty();
        UUID id;
        try {
            id = UUID.fromString(trilhaId);
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // não é UUID → subject
        }
        return roletaTrilhaRepository.findById(id);
    }

    /** Resolve as questões (escolha única, com alternativas) de uma roleta gerenciada. */
    private List<Question> resolveManagedQuestions(RoletaTrilha t) {
        List<Question> questions;
        if (RoletaTrilha.MODE_QUESTIONS.equals(t.getSelectionMode())) {
            if (t.getQuestionIds() == null || t.getQuestionIds().isEmpty()) return List.of();
            questions = questionRepository.findWithOptionsByIds(t.getQuestionIds());
        } else {
            if (t.getTags() == null || t.getTags().isEmpty()) return List.of();
            questions = questionRepository.findByTagsWithOptions(t.getTags());
        }
        // Segurança extra: exclui múltipla escolha (pode ter sido convertida após a curadoria).
        return questions.stream()
            .filter(q -> !"multiple".equals(q.getQuestionType()))
            .toList();
    }

    /**
     * Soma as questões por dificuldade da disciplina em [easy, medium, hard].
     * Difficulty nula/desconhecida cai em MEDIUM — mesmo default usado ao servir questões.
     */
    private long[] diffCounts(String subject) {
        long[] counts = new long[3]; // 0=EASY, 1=MEDIUM, 2=HARD
        for (Object[] row : questionRepository.countDifficultiesBySubject(subject)) {
            String d = row[0] != null ? row[0].toString().trim().toUpperCase() : "MEDIUM";
            long c = ((Number) row[1]).longValue();
            switch (d) {
                case "EASY" -> counts[0] += c;
                case "HARD" -> counts[2] += c;
                default -> counts[1] += c; // MEDIUM, vazio ou valor desconhecido
            }
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public TrilhaQuestionsResponse getQuestionsForTrilha(String trilhaId) {
        return getQuestionsForTrilha(trilhaId, Set.of());
    }

    /**
     * Lote de questões para o ALUNO: só de trilha que ele pode jogar (existe, seção, XP e plano —
     * as mesmas regras da listagem). Antes o endpoint nem recebia o usuário: qualquer id servia,
     * inclusive roleta Premium para Free e trilha ainda travada.
     */
    @Transactional(readOnly = true)
    public TrilhaQuestionsResponse getQuestionsForTrilha(String trilhaId, Set<String> excludeIds, String userEmail) {
        assertTrilhaPlayable(userEmail, trilhaId);
        return getQuestionsForTrilha(trilhaId, excludeIds);
    }

    /**
     * Garante que a trilha está na lista do usuário e liberada. Reusa {@link #getTrilhas} para que as
     * regras (seção, desbloqueio por XP, gate Premium, só provas publicadas) tenham uma fonte única.
     */
    TrilhaItem assertTrilhaPlayable(String userEmail, String trilhaId) {
        if (trilhaId == null || trilhaId.isBlank()) throw BusinessException.notFound("Trilha");
        TrilhaItem item = getTrilhas(userEmail).stream()
            .filter(t -> trilhaId.equals(t.id()))
            .findFirst()
            .orElseThrow(() -> BusinessException.notFound("Trilha"));
        if (item.premiumLocked()) {
            throw BusinessException.paymentRequired("Esta trilha é exclusiva do Premium.");
        }
        if (item.locked()) {
            throw BusinessException.forbidden("Trilha ainda bloqueada: ganhe mais XP para liberar.");
        }
        return item;
    }

    /** Reinícios manuais ("Recomeçar") por trilha por dia. Sem teto, reiniciar virava farm de XP/moedas. */
    static final int DEFAULT_MAX_RESTARTS_PER_DAY = 3;
    static final String SETTING_MAX_RESTARTS_PER_DAY = "gamification.roleta.max_restarts_per_day";

    private void assertRestartAllowed(UUID userId, String trilhaId) {
        int max = settingsService.getInt(SETTING_MAX_RESTARTS_PER_DAY, DEFAULT_MAX_RESTARTS_PER_DAY);
        java.time.ZoneId zone = settingsService.getZone();
        if (zone == null) zone = java.time.ZoneId.of("America/Sao_Paulo");
        java.time.Instant startOfDay = java.time.LocalDate.now(zone).atStartOfDay(zone).toInstant();
        long today = sessionRepository.countByUserIdAndTrilhaIdAndCycleStartTrueAndStartedAtAfter(
            userId, trilhaId, startOfDay);
        if (today >= max) {
            throw BusinessException.badRequest(
                "Você já recomeçou esta trilha " + max + " vezes hoje. Continue de onde parou ou tente amanhã.");
        }
    }

    /**
     * A questão pertence ao conjunto jogável da trilha? (escolha única, de prova PUBLICADA e da
     * disciplina / família de prova / curadoria da trilha). Sem isto, uma sessão de qualquer trilha
     * aceitava QUALQUER questão do banco — inclusive de simulado em andamento e de prova em DRAFT.
     */
    boolean questionBelongsToTrilha(String trilhaId, Question q) {
        if (trilhaId == null || q == null || "multiple".equals(q.getQuestionType())) return false;
        Optional<RoletaTrilha> managed = trilhaId.startsWith(INFINITA_PREFIX)
            ? Optional.empty() : resolveManagedTrilha(trilhaId);
        if (managed.isPresent()) {
            RoletaTrilha t = managed.get();
            if (!t.isActive()) return false;
            if (RoletaTrilha.MODE_QUESTIONS.equals(t.getSelectionMode())) {
                // Curadoria explícita do admin: vale a escolha dele.
                return t.getQuestionIds() != null && t.getQuestionIds().contains(q.getQuestionId());
            }
            boolean tagged = t.getTags() != null && q.getTags() != null
                && q.getTags().stream().anyMatch(t.getTags()::contains);
            return tagged && "PUBLISHED".equals(examStatusAndType(q)[0]);
        }
        String[] st = examStatusAndType(q);
        if (!"PUBLISHED".equals(st[0])) return false;
        if (trilhaId.startsWith(INFINITA_PREFIX)) {
            return trilhaId.substring(INFINITA_PREFIX.length()).equals(st[1]);
        }
        return trilhaId.equals(q.getSubject());
    }

    /** [status, examType] da prova da questão ("" quando não há prova). */
    private String[] examStatusAndType(Question q) {
        List<Object[]> rows = questionRepository.findExamStatusAndTypeByQuestionId(q.getQuestionId());
        if (rows == null || rows.isEmpty() || rows.get(0) == null) return new String[]{"", ""};
        Object[] r = rows.get(0);
        return new String[]{
            r.length > 0 && r[0] != null ? r[0].toString() : "",
            r.length > 1 && r[1] != null ? r[1].toString() : ""};
    }

    /**
     * @param excludeIds ids de questão a excluir do lote (tipicamente as já respondidas na sessão
     *                   corrente) — evita repetir o que o cliente já buscou em chamadas anteriores.
     */
    @Transactional(readOnly = true)
    public TrilhaQuestionsResponse getQuestionsForTrilha(String trilhaId, Set<String> excludeIds) {
        // Trilha Infinita ("infinita:<EXAM_TYPE>"): TODAS as questões daquele tipo de prova
        // (todas as matérias e dificuldades, escolha única).
        List<Question> pool;
        if (trilhaId != null && trilhaId.startsWith(INFINITA_PREFIX)) {
            String examType = trilhaId.substring(INFINITA_PREFIX.length());
            pool = questionRepository.findByExamTypeWithOptions(examType);
        } else {
            // Roleta gerenciada (id = UUID) resolve por tags/questões; senão, trata como subject.
            pool = resolveManagedTrilha(trilhaId)
                .map(this::resolveManagedQuestions)
                .orElseGet(() -> questionRepository.findBySubjectWithOptions(trilhaId));
        }

        // Nunca devolve o acervo inteiro numa resposta só — embaralha e corta em um lote pequeno,
        // excluindo o que o cliente já tem. Ver QUESTIONS_BATCH_SIZE.
        List<Question> candidates = (excludeIds == null || excludeIds.isEmpty())
            ? new ArrayList<>(pool)
            : pool.stream().filter(q -> !excludeIds.contains(q.getQuestionId().toString())).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Collections.shuffle(candidates);
        List<Question> questions = candidates.size() > QUESTIONS_BATCH_SIZE
            ? candidates.subList(0, QUESTIONS_BATCH_SIZE)
            : candidates;

        Map<UUID, String> originByExam = originMap(questions);

        List<TrilhaQuestionsResponse.RoletaQuestionItem> items = questions.stream()
            .filter(q -> q.getStatement() != null && !q.getOptions().isEmpty())
            .map(q -> {
                List<TrilhaQuestionsResponse.OptionItem> opts = q.getOptions().stream()
                    .map(o -> {
                        String label = (o.getLabel() != null && !o.getLabel().isBlank())
                            ? o.getLabel()
                            : String.valueOf((char) ('A' + o.getPosition()));
                        return new TrilhaQuestionsResponse.OptionItem(
                            o.getAnswerId().toString(), label, o.getStatement());
                    })
                    .toList();
                return new TrilhaQuestionsResponse.RoletaQuestionItem(
                    q.getQuestionId().toString(), q.getStatement(), q.getSubject(),
                    q.getDifficulty() != null ? q.getDifficulty() : "MEDIUM",
                    q.getExamId() != null ? originByExam.getOrDefault(q.getExamId(), "") : "", opts);
            })
            .toList();

        return new TrilhaQuestionsResponse(trilhaId, items);
    }

    /** Mapa examId → rótulo de origem ("ENEM 2023") para as questões dadas. */
    private Map<UUID, String> originMap(List<Question> questions) {
        Set<UUID> examIds = questions.stream()
            .map(Question::getExamId).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (examIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        for (Exam e : examRepository.findAllById(examIds)) {
            map.put(e.getExamId(), com.platform.modules.exams.ExamOriginUtil.originLabel(e));
        }
        return map;
    }

    @Transactional
    public StartSessionResponse startSession(StartSessionRequest req, String userEmail) {
        User user = findUser(userEmail);
        // Só trilha liberada para este usuário (antes: qualquer trilhaId criava sessão e farmava XP).
        assertTrilhaPlayable(userEmail, req.trilhaId());

        Optional<RoletaSession> existing =
            sessionRepository.findByUserIdAndTrilhaIdAndStatus(user.getId(), req.trilhaId(), "IN_PROGRESS");

        List<UUID> usedIds;
        RoletaSession session;
        boolean newCycle = false;
        if (existing.isPresent()) {
            session = existing.get();
            usedIds = answerRepository.findUsedQuestionIds(session.getId());
        } else {
            // Nova sessão: continua de onde o ciclo atual parou (exclui o que já foi respondido).
            // Se a trilha já foi CONCLUÍDA (todas as questões respondidas no ciclo) ou o usuário
            // pediu "Recomeçar", abre um novo ciclo: progresso volta a 0% e nada fica excluído —
            // antes, refazer uma trilha concluída abria uma sessão sem nenhuma questão disponível.
            usedIds = answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(user.getId(), req.trilhaId());
            long total = trilhaQuestionCount(req.trilhaId());
            boolean completed = total > 0 && usedIds.size() >= total;
            // "Recomeçar" com a trilha incompleta zera o ciclo — limitado por dia (antifarm).
            // Concluir a trilha de verdade abre ciclo novo sem limite (é jogo legítimo).
            if (req.isRestart() && !completed) assertRestartAllowed(user.getId(), req.trilhaId());
            newCycle = req.isRestart() || completed;
            if (newCycle) usedIds = List.of();
            session = sessionRepository.save(RoletaSession.builder()
                .userId(user.getId())
                .trilhaId(req.trilhaId())
                .livesRemaining(roletaConfig.getMaxLives())
                .cycleStart(newCycle)
                .build());
        }

        log.info("event=start_session trilha={} user={} existing={} new_cycle={} usedIds_count={}",
            req.trilhaId(), user.getId(), existing.isPresent(), newCycle, usedIds.size());

        return toStartSessionResponse(session, usedIds, user);
    }

    /** Total de questões jogáveis da trilha (Infinita / roleta gerenciada / disciplina). */
    private long trilhaQuestionCount(String trilhaId) {
        if (trilhaId == null) return 0;
        if (trilhaId.startsWith(INFINITA_PREFIX)) {
            return questionRepository.countByExamType(trilhaId.substring(INFINITA_PREFIX.length()));
        }
        return resolveManagedTrilha(trilhaId)
            .map(t -> (long) resolveManagedQuestions(t).size())
            .orElseGet(() -> questionRepository.countBySubject(trilhaId));
    }

    @Transactional
    public SubmitRoletaAnswerResponse submitAnswer(String sessionId, SubmitRoletaAnswerRequest req, String userEmail) {
        User user = findUser(userEmail);
        RoletaSession session = findSessionOwned(sessionId, user.getId());

        if (!"IN_PROGRESS".equals(session.getStatus())) {
            throw BusinessException.badRequest("Sessão não está em andamento");
        }

        UUID questionId = UUID.fromString(req.questionId());
        UUID optionId = UUID.fromString(req.selectedOptionId());

        // Antifraude (anti-replay): a mesma questão não pode ser respondida duas vezes na sessão
        // NEM no ciclo da trilha (antes bastava abrir uma sessão nova para repetir o par correto).
        if (answerRepository.existsBySessionIdAndQuestionId(session.getId(), questionId)
                || answerRepository.findAllAnsweredQuestionIdsForUserAndTrilha(user.getId(), session.getTrilhaId())
                    .contains(questionId)) {
            throw BusinessException.badRequest("Esta questão já foi respondida nesta trilha.");
        }

        Question question = questionRepository.findWithOptionsById(questionId)
            .orElseThrow(() -> BusinessException.notFound("Questão"));
        // A questão precisa ser da trilha da sessão (mesmo 404 de inexistente).
        if (!questionBelongsToTrilha(session.getTrilhaId(), question)) {
            throw BusinessException.notFound("Questão");
        }

        // A alternativa DEVE pertencer à questão enviada (não aceitar um id de opção de outra questão).
        QuestionOption option = question.getOptions().stream()
            .filter(o -> o.getAnswerId().equals(optionId))
            .findFirst()
            .orElseThrow(() -> BusinessException.badRequest("Alternativa não pertence à questão."));

        QuestionOption correctOption = question.getOptions().stream()
            .filter(QuestionOption::isCorrect)
            .findFirst()
            .orElse(null);
        String correctOptionId = correctOption != null ? correctOption.getAnswerId().toString() : null;
        // Revisão inline da Trilha: comentário didático da correta (sempre) e da marcada (para o erro).
        String correctComment = correctOption != null ? correctOption.getComment() : null;
        String selectedComment = option.getComment();

        boolean correct = option.isCorrect();
        String difficulty = question.getDifficulty() != null ? question.getDifficulty() : "MEDIUM";

        int xpBase = switch (session.getDiff()) {
            case 0 -> 10;
            case 1 -> 20;
            default -> 30;
        };

        // Ofensiva: responder já conta o dia de estudo (não só ao finalizar a sessão).
        studyStreakService.recordStudy(user);
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        // Free sem corações não responde (402) — o servidor é a fonte da verdade. Antes só o
        // cliente barrava: sair da trilha e entrar de novo liberava mais uma questão com 0 corações.
        if (heartsService.status(user.getId(), progress).blocked()) {
            throw BusinessException.paymentRequired("Você está sem corações.");
        }

        boolean diffLeveled = false;
        int xpEarned = 0;
        HeartsStatus hearts;
        com.platform.modules.powerup.dto.TrilhaProgressDto trilhaProgress;
        com.platform.modules.powerup.dto.PowerUpGrantDto powerUpGrant = null;

        if (correct) {
            int newConsec = session.getConsecutivos() + 1;
            // Bônus de sequência: +5 por acerto seguido, com teto de +20 (sem teto, sequências
            // longas inflavam o XP — rebalanceamento 2026-10-12).
            int bonus = (newConsec >= 2) ? Math.min(STREAK_BONUS_CAP, (newConsec - 1) * 5) : 0;
            xpEarned = xpBase + bonus;
            session.setConsecutivos(newConsec);
            session.setSessionXp(session.getSessionXp() + xpEarned);
            session.setTotalCorrect(session.getTotalCorrect() + 1);

            if (session.getDiff() < 2 && newConsec >= roletaConfig.getAdaptTrigger()) {
                session.setDiff(session.getDiff() + 1);
                session.setConsecutivos(0);
                diffLeveled = true;
            }
            // Sequência crua (não zera ao subir de nível) — conquistas Gênio / Preciso de Ajuda.
            session.setCorrectStreak(session.getCorrectStreak() + 1);
            session.setWrongStreak(0);
            // #4 Feedback imediato: credita XP e moedas no saldo REAL a cada acerto (estilo Duolingo).
            int coinsPerCorrect = settingsService.getInt(SettingKeys.COINS_ROLETA_PER_CORRECT, 4);
            coinService.credit(progress, coinsPerCorrect, CoinService.TYPE_ROLETA_REWARD, "roleta:" + session.getId());
            session.setSessionCoins(session.getSessionCoins() + coinsPerCorrect);
            xpService.credit(progress, xpEarned, "roleta_answer");
            hearts = heartsService.status(user.getId(), progress);
            // Gamificação da Trilha: avança nível (global + por trilha) e sorteia power-up ao subir de nível.
            var outcome = powerUpService.onCorrectAnswer(user, progress, session.getTrilhaId(), hearts.premium());
            trilhaProgress = outcome.progress();
            powerUpGrant = outcome.grant();
        } else {
            session.setConsecutivos(0);
            session.setWrongStreak(session.getWrongStreak() + 1);
            session.setCorrectStreak(0);
            // Corações por usuário: erro consome 1 coração (somente Free). Premium é no-op.
            hearts = heartsService.consumeOnWrong(user.getId(), progress);
            trilhaProgress = powerUpService.currentTrilhaProgress(
                user.getId(), session.getTrilhaId(), progress.getTrilhaLevel());
        }

        session.setTotalAnswered(session.getTotalAnswered() + 1);
        sessionRepository.save(session);

        answerRepository.save(RoletaSessionAnswer.builder()
            .sessionId(session.getId())
            .questionId(questionId)
            .selectedOptionId(optionId)
            .correct(correct)
            .difficulty(difficulty)
            .xpEarned(xpEarned)
            .consecutivosAtAnswer(session.getConsecutivos())
            .build());

        // Conquistas por sequência de respostas na roleta.
        var unlocked = achievementEngine.onRoletaAnswer(user, progress, session.getCorrectStreak(), session.getWrongStreak());

        // Revisar meus erros: errou -> entra/reseta na fila de revisão espaçada.
        if (!correct) reviewService.recordWrong(user.getId(), questionId, ReviewService.SRC_TRILHA);

        // Metas do aluno: conta a questão respondida e, no acerto, a maior sequência de acertos.
        // Passa o subject para os desafios com filtro de conteúdo (disciplina).
        challengeProgressService.answeredQuestion(user.getId(), question.getSubject());
        if (correct) challengeProgressService.reachedCorrectStreak(user.getId(), session.getCorrectStreak(), question.getSubject());

        return new SubmitRoletaAnswerResponse(
            correct, correctOptionId, xpEarned,
            session.getConsecutivos(), session.getSessionXp(), session.getSessionCoins(),
            hearts.lives(), hearts.blocked(), diffLeveled, session.getDiff(),
            session.getTotalAnswered(), session.getTotalCorrect(),
            hearts.resetAt() != null ? hearts.resetAt().toString() : null,
            hearts.secondsToReset(),
            unlocked,
            trilhaProgress,
            powerUpGrant,
            correctComment,
            selectedComment
        );
    }

    @Transactional
    public FinishRoletaSessionResponse finishSession(String sessionId, String userEmail) {
        return endSession(sessionId, userEmail, false);
    }

    @Transactional
    public FinishRoletaSessionResponse abandonSession(String sessionId, String userEmail) {
        return endSession(sessionId, userEmail, true);
    }

    @Transactional
    public HeartsResponse getHearts(String userEmail) {
        User user = findUser(userEmail);
        // Auto-cura a janela de recarga (estados órfãos com lives<max e sem reset_at).
        HeartsStatus hs = userProgressRepository.findByUserId(user.getId())
            .map(p -> heartsService.statusEnsuringWindow(user.getId(), p))
            .orElseGet(() -> heartsService.status(user.getId(),
                UserProgress.builder().user(user).build()));
        return new HeartsResponse(
            hs.lives(), hs.max(), hs.blocked(),
            hs.resetAt() != null ? hs.resetAt().toString() : null,
            hs.secondsToReset(), hs.premium()
        );
    }

    @Transactional(readOnly = true)
    public Optional<StartSessionResponse> getActiveSession(String trilhaId, String userEmail) {
        User user = findUser(userEmail);
        return sessionRepository.findByUserIdAndTrilhaIdAndStatus(user.getId(), trilhaId, "IN_PROGRESS")
            .map(session -> {
                List<UUID> usedIds = answerRepository.findUsedQuestionIds(session.getId());
                return toStartSessionResponse(session, usedIds, user);
            });
    }

    private FinishRoletaSessionResponse endSession(String sessionId, String userEmail, boolean abandoned) {
        User user = findUser(userEmail);
        RoletaSession session = findSessionOwned(sessionId, user.getId());

        if ("FINISHED".equals(session.getStatus())) {
            throw BusinessException.badRequest("Sessão já finalizada");
        }

        // Moedas/XP já foram creditados a cada acerto (#4). Aqui só finaliza a sessão,
        // atualiza streak/conquistas/trilha e persiste o progresso.
        int totalCoins = session.getSessionCoins();
        session.setStatus("FINISHED");
        session.setAbandoned(abandoned);
        session.setFinishedAt(Instant.now());
        sessionRepository.save(session);

        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        xpService.updateStreak(user, progress);
        var unlocked = achievementEngine.onRoletaFinished(user, progress);
        userProgressRepository.save(progress);

        // Meta do aluno: ofensiva diária (KEEP_STREAK) após atualizar o streak.
        challengeProgressService.reachedDailyStreak(user.getId(), progress.getStreakDays());

        boolean trailAdvanced = !abandoned && trailService.advance(user);
        if (trailAdvanced) {
            log.info("event=roleta_trail_advanced user_id={} session_id={}", user.getId(), sessionId);
        }

        List<RoletaSessionAnswer> answers = answerRepository.findBySessionId(session.getId());
        Map<String, long[]> diffMap = new LinkedHashMap<>();
        for (String d : List.of("EASY", "MEDIUM", "HARD")) diffMap.put(d, new long[]{0, 0});
        for (RoletaSessionAnswer a : answers) {
            String d = a.getDifficulty() != null ? a.getDifficulty().toUpperCase() : "MEDIUM";
            long[] stats = diffMap.computeIfAbsent(d, k -> new long[]{0, 0});
            stats[0]++;
            if (a.isCorrect()) stats[1]++;
        }

        List<FinishRoletaSessionResponse.DiffStat> diffStats = diffMap.entrySet().stream()
            .filter(e -> e.getValue()[0] > 0)
            .map(e -> new FinishRoletaSessionResponse.DiffStat(
                e.getKey(), (int) e.getValue()[0], (int) e.getValue()[1]))
            .toList();

        double accuracy = session.getTotalAnswered() > 0
            ? Math.round((double) session.getTotalCorrect() / session.getTotalAnswered() * 10000.0) / 100.0
            : 0.0;

        return new FinishRoletaSessionResponse(
            sessionId, "FINISHED", abandoned,
            session.getTotalAnswered(), session.getTotalCorrect(),
            accuracy, session.getSessionXp(), totalCoins, diffStats,
            trailAdvanced, unlocked
        );
    }

    private StartSessionResponse toStartSessionResponse(RoletaSession session, List<UUID> usedIds, User user) {
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        HeartsStatus hearts = heartsService.status(user.getId(), progress);
        // Progresso do Nível da Trilha já na abertura: sem ele o HUD só aparecia após a 1ª resposta
        // e parecia que o "quanto falta para o prêmio" tinha zerado ao sair e voltar.
        com.platform.modules.powerup.dto.TrilhaProgressDto trilhaProgress = powerUpService.currentTrilhaProgress(
            user.getId(), session.getTrilhaId(), progress.getTrilhaLevel());
        List<String> usedStrings = usedIds.stream().map(UUID::toString).toList();
        return new StartSessionResponse(
            session.getId().toString(), session.getTrilhaId(), session.getStatus(),
            session.getDiff(), session.getConsecutivos(), session.getSessionXp(),
            session.getSessionCoins(), hearts.lives(),
            session.getTotalAnswered(), session.getTotalCorrect(),
            roletaConfig.isLivesGate(), hearts.max(), usedStrings,
            hearts.blocked(),
            hearts.resetAt() != null ? hearts.resetAt().toString() : null,
            hearts.secondsToReset(),
            trilhaProgress
        );
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
    }

    private RoletaSession findSessionOwned(String sessionId, UUID userId) {
        RoletaSession session = sessionRepository.findById(UUID.fromString(sessionId))
            .orElseThrow(() -> BusinessException.notFound("Sessão"));
        if (!session.getUserId().equals(userId)) {
            throw BusinessException.forbidden();
        }
        return session;
    }

    /**
     * Ativa um power-up do inventário durante a partida. O efeito que precisa do gabarito
     * (revelar / remover incorretas) é resolvido no servidor, sem expor o gabarito antes da hora.
     */
    @Transactional
    public com.platform.modules.powerup.dto.ActivatePowerUpResponse activatePowerUp(
            String sessionId, String code, String questionId, String userEmail) {
        User user = findUser(userEmail);
        RoletaSession session = findSessionOwned(sessionId, user.getId());
        if (!"IN_PROGRESS".equals(session.getStatus())) {
            throw BusinessException.badRequest("Sessão não está em andamento");
        }

        UUID qid;
        try {
            qid = UUID.fromString(questionId);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw BusinessException.notFound("Questão");
        }
        Question question = questionRepository.findWithOptionsById(qid)
            .orElseThrow(() -> BusinessException.notFound("Questão"));
        // "Responder a questão"/"Remover incorretas" só valem para uma questão desta trilha ainda não
        // respondida nesta sessão — senão o power-up virava revelador de gabarito de simulado/desafio.
        if (!questionBelongsToTrilha(session.getTrilhaId(), question)
                || answerRepository.existsBySessionIdAndQuestionId(session.getId(), qid)) {
            throw BusinessException.notFound("Questão");
        }

        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        boolean premium = heartsService.status(user.getId(), progress).premium();

        // Coração é inútil para Premium — valida ANTES de consumir o power-up.
        if ("extra_heart".equals(code) && premium) {
            throw BusinessException.badRequest("Premium já tem corações ilimitados.");
        }

        int remaining = powerUpService.consume(user.getId(), code);

        switch (code) {
            case "skip_question" -> {
                return new com.platform.modules.powerup.dto.ActivatePowerUpResponse(
                    code, remaining, null, null, null, null);
            }
            case "reveal_answer" -> {
                QuestionOption correctOpt = question.getOptions().stream()
                    .filter(QuestionOption::isCorrect).findFirst().orElse(null);
                String correctId = correctOpt != null ? correctOpt.getAnswerId().toString() : null;
                String comment = correctOpt != null ? correctOpt.getComment() : null;
                return new com.platform.modules.powerup.dto.ActivatePowerUpResponse(
                    code, remaining, correctId, comment, null, null);
            }
            case "remove_wrong" -> {
                java.util.List<String> wrong = new java.util.ArrayList<>(question.getOptions().stream()
                    .filter(o -> !o.isCorrect())
                    .map(o -> o.getAnswerId().toString())
                    .toList());
                java.util.Collections.shuffle(wrong);
                java.util.List<String> hidden = wrong.stream().limit(3).toList();
                return new com.platform.modules.powerup.dto.ActivatePowerUpResponse(
                    code, remaining, null, null, hidden, null);
            }
            case "extra_heart" -> {
                HeartsStatus hs = heartsService.addPurchased(user.getId(), progress, 1);
                return new com.platform.modules.powerup.dto.ActivatePowerUpResponse(
                    code, remaining, null, null, null, hs.lives());
            }
            default -> throw BusinessException.badRequest("Power-up desconhecido: " + code);
        }
    }
}
