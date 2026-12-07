package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminInsightsDtos.ComparisonRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.ConversionInsightsResponse;
import com.platform.modules.admin.dto.AdminInsightsDtos.ConversionSummary;
import com.platform.modules.admin.dto.AdminInsightsDtos.DifficultyInsightsResponse;
import com.platform.modules.admin.dto.AdminInsightsDtos.DifficultySummary;
import com.platform.modules.admin.dto.AdminInsightsDtos.EngagedFreeUser;
import com.platform.modules.admin.dto.AdminInsightsDtos.EventsInsight;
import com.platform.modules.admin.dto.AdminInsightsDtos.FrictionRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.FunnelStep;
import com.platform.modules.admin.dto.AdminInsightsDtos.OptionStat;
import com.platform.modules.admin.dto.AdminInsightsDtos.PaywallRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.PlanSourceRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.QuestionStat;
import com.platform.modules.admin.dto.AdminInsightsDtos.SegmentRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.SimuladoExits;
import com.platform.modules.admin.dto.AdminInsightsDtos.SubjectStat;
import com.platform.modules.admin.repository.InsightsQueries;
import com.platform.modules.admin.repository.InsightsQueries.EventCoverageRow;
import com.platform.modules.admin.repository.InsightsQueries.OptionCountRow;
import com.platform.modules.admin.repository.InsightsQueries.OptionRow;
import com.platform.modules.admin.repository.InsightsQueries.PurchaseFunnelRow;
import com.platform.modules.admin.repository.InsightsQueries.QuestionRow;
import com.platform.modules.admin.repository.InsightsQueries.SimuladoExitRow;
import com.platform.modules.admin.repository.InsightsQueries.SubjectRow;
import com.platform.modules.admin.repository.InsightsQueries.SummaryRow;
import com.platform.modules.admin.repository.InsightsQueries.UserFunnelRow;
import com.platform.modules.roleta.SubjectArea;
import com.platform.modules.sections.StudySection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/**
 * Área "Inteligência" do admin (Camada 1 — só com dados que o sistema já guarda):
 * <ul>
 *   <li><b>Onde os alunos mais erram:</b> acerto por disciplina e por questão, alternativa errada
 *       que mais engana, chute rápido e questões com dificuldade cadastrada desalinhada.</li>
 *   <li><b>Por que não viram Premium:</b> jornada do cadastro ao pagamento, comportamento de quem
 *       paga × quem não paga, sinais de limite do Free, conversão por segmento e os Free mais ativos.</li>
 * </ul>
 * Cada resposta traz {@code findings}: as principais descobertas já escritas para decisão.
 */
@Service
@RequiredArgsConstructor
public class AdminInsightsService {

    /** Erro respondido abaixo disso (s) no simulado conta como provável chute. */
    static final int FAST_SECONDS = 20;
    static final int DEFAULT_MIN_ANSWERS = 10;
    private static final int LIST_LIMIT = 30;
    private static final int SNIPPET_LENGTH = 160;
    /** Disciplina só entra nos achados com pelo menos isso de respostas (evita conclusão com amostra minúscula). */
    private static final int MIN_SUBJECT_ANSWERS_FOR_FINDING = 20;
    /** "Free muito ativo": respostas nos últimos 30 dias. */
    private static final int ENGAGED_ANSWERS_30D = 50;
    private static final int SEGMENT_MIN_USERS_FOR_FINDING = 5;
    private static final Locale PT_BR = Locale.of("pt", "BR");
    /** Achado baseado em eventos só com pelo menos isso de pessoas na etapa. */
    private static final int MIN_EVENTS_FOR_FINDING = 5;

    private final InsightsQueries queries;

    // ─── Onde os alunos mais erram ──────────────────────────────────────────────

    @Transactional(readOnly = true)
    public DifficultyInsightsResponse difficulties(int days, String source, String examType, Integer minAnswers) {
        Instant since = since(days);
        String src = normalizeSource(source);
        String type = examType == null ? "" : examType.trim();
        int min = minAnswers == null ? DEFAULT_MIN_ANSWERS : Math.max(1, Math.min(minAnswers, 1000));

        SummaryRow s = queries.summary(since, src, type);
        DifficultySummary summary = new DifficultySummary(
            s.answers(), s.students(), s.questions(), pct(s.correct(), s.answers()), round1(s.avgTime()));

        List<SubjectRow> subjectRows = queries.subjects(since, src, type, FAST_SECONDS);
        long wrongTimed = subjectRows.stream().mapToLong(SubjectRow::wrongTimed).sum();
        long fastWrong = subjectRows.stream().mapToLong(SubjectRow::fastWrong).sum();
        List<SubjectStat> subjects = subjectRows.stream()
            .map(AdminInsightsService::toSubjectStat)
            .sorted(Comparator.comparing(SubjectStat::accuracyPct, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SubjectStat::answers, Comparator.reverseOrder()))
            .toList();

        List<QuestionRow> questionRows = queries.questions(since, src, type, min);
        Map<UUID, Map<UUID, Long>> countsByQuestion = new HashMap<>();
        for (OptionCountRow r : queries.optionCounts(since, src, type)) {
            countsByQuestion.computeIfAbsent(r.questionId(), k -> new HashMap<>()).put(r.optionId(), r.count());
        }

        List<QuestionRow> hardest = questionRows.stream()
            .sorted(Comparator.comparingDouble((QuestionRow q) -> ratio(q.correct(), q.answers()))
                .thenComparing(QuestionRow::answers, Comparator.reverseOrder()))
            .limit(LIST_LIMIT)
            .toList();
        List<QuestionRow> miscalibrated = questionRows.stream()
            .filter(q -> calibration(q) != null)
            .sorted(Comparator.comparingDouble(AdminInsightsService::calibrationGap).reversed())
            .limit(LIST_LIMIT)
            .toList();

        // Alternativas: todas as questões com amostra, para contar "pegadinhas" no geral;
        // enunciados só das que aparecem nas listas.
        Set<UUID> allIds = questionRows.stream().map(QuestionRow::questionId).collect(Collectors.toSet());
        Map<UUID, List<OptionRow>> optionsByQuestion = queries.options(allIds).stream()
            .collect(Collectors.groupingBy(OptionRow::questionId, LinkedHashMap::new, Collectors.toList()));
        Set<UUID> listedIds = new LinkedHashSet<>();
        hardest.forEach(q -> listedIds.add(q.questionId()));
        miscalibrated.forEach(q -> listedIds.add(q.questionId()));
        Map<UUID, String> statements = new HashMap<>();
        queries.statements(listedIds).forEach(r -> statements.put(r.questionId(), r.statement()));

        List<QuestionStat> hardestStats = hardest.stream()
            .map(q -> toQuestionStat(q, optionsByQuestion, countsByQuestion, statements, false)).toList();
        List<QuestionStat> miscalibratedStats = miscalibrated.stream()
            .map(q -> toQuestionStat(q, optionsByQuestion, countsByQuestion, statements, true)).toList();

        long traps = questionRows.stream()
            .filter(q -> "single".equalsIgnoreCase(q.questionType()))
            .filter(q -> isTrap(optionsByQuestion.getOrDefault(q.questionId(), List.of()),
                countsByQuestion.getOrDefault(q.questionId(), Map.of())))
            .count();

        SimuladoExitRow ex = queries.simuladoExits(since);
        SimuladoExits exits = new SimuladoExits(ex.exits(), ex.pauses(), ex.leaves(),
            round1(ex.avgAnswered()), round1(ex.avgProgressPct()));

        List<String> findings = difficultyFindings(summary, subjects, hardestStats, questionRows, traps, min,
            wrongTimed, fastWrong);
        if (exits.exits() >= MIN_EVENTS_FOR_FINDING && exits.avgProgressPct() != null) {
            findings.add(String.format(Locale.ROOT,
                "%s sem finalizar; em média o aluno sai com %s%% da prova respondida.",
                plural(exits.exits(), "saída do simulado", "saídas do simulado"), fmt1(exits.avgProgressPct())));
        }
        return new DifficultyInsightsResponse(findings, summary, subjects, hardestStats, miscalibratedStats,
            queries.examTypes(), min, exits);
    }

    private static SubjectStat toSubjectStat(SubjectRow r) {
        SubjectArea area = SubjectArea.resolve(r.subject());
        return new SubjectStat(
            r.subject(), area == null ? null : area.name(), r.answers(), r.students(),
            pct(r.correct(), r.answers()),
            pct(r.easyC(), r.easyN()), pct(r.mediumC(), r.mediumN()), pct(r.hardC(), r.hardN()),
            round1(r.timeCorrect()), round1(r.timeWrong()), pct(r.fastWrong(), r.wrongTimed()));
    }

    private static QuestionStat toQuestionStat(QuestionRow q, Map<UUID, List<OptionRow>> optionsByQuestion,
                                               Map<UUID, Map<UUID, Long>> countsByQuestion,
                                               Map<UUID, String> statements, boolean withCalibration) {
        List<OptionStat> options = new ArrayList<>();
        String correctLabel = null;
        String topWrongLabel = null;
        long topWrongCount = 0;
        // Questão múltipla: a resposta guarda só a 1ª marcada, então a distribuição enganaria.
        if ("single".equalsIgnoreCase(q.questionType())) {
            Map<UUID, Long> counts = countsByQuestion.getOrDefault(q.questionId(), Map.of());
            for (OptionRow o : optionsByQuestion.getOrDefault(q.questionId(), List.of())) {
                long c = counts.getOrDefault(o.optionId(), 0L);
                options.add(new OptionStat(o.label(), o.correct(), c, pct(c, q.answers())));
                if (o.correct()) {
                    correctLabel = o.label();
                } else if (c > topWrongCount) {
                    topWrongCount = c;
                    topWrongLabel = o.label();
                }
            }
        }
        return new QuestionStat(
            q.questionId().toString(), q.examId().toString(), q.questionCode(), q.examName(), q.subject(),
            q.difficulty(), q.answers(), pct(q.correct(), q.answers()), round1(q.avgTime()),
            snippet(statements.get(q.questionId())), correctLabel,
            topWrongLabel, topWrongLabel == null ? null : pct(topWrongCount, q.answers()),
            options, withCalibration ? calibration(q) : null);
    }

    /** HARDER = mais difícil do que o cadastrado; EASIER = mais fácil; null = coerente. */
    static String calibration(QuestionRow q) {
        double acc = ratio(q.correct(), q.answers()) * 100;
        String d = q.difficulty() == null ? "MEDIUM" : q.difficulty();
        return switch (d) {
            case "EASY" -> acc < 50 ? "HARDER" : null;
            case "HARD" -> acc > 70 ? "EASIER" : null;
            default -> acc < 25 ? "HARDER" : acc > 90 ? "EASIER" : null;
        };
    }

    /** Distância até o limite da faixa esperada, para ordenar as mais desalinhadas primeiro. */
    private static double calibrationGap(QuestionRow q) {
        double acc = ratio(q.correct(), q.answers()) * 100;
        String d = q.difficulty() == null ? "MEDIUM" : q.difficulty();
        return switch (d) {
            case "EASY" -> 50 - acc;
            case "HARD" -> acc - 70;
            default -> acc < 25 ? 25 - acc : acc - 90;
        };
    }

    /** Pegadinha: alguma alternativa errada foi mais marcada que a certa. */
    static boolean isTrap(List<OptionRow> options, Map<UUID, Long> counts) {
        long correct = 0;
        long topWrong = 0;
        boolean hasCorrect = false;
        for (OptionRow o : options) {
            long c = counts.getOrDefault(o.optionId(), 0L);
            if (o.correct()) {
                hasCorrect = true;
                correct += c;
            } else {
                topWrong = Math.max(topWrong, c);
            }
        }
        return hasCorrect && topWrong > correct;
    }

    private static List<String> difficultyFindings(DifficultySummary summary, List<SubjectStat> subjects,
                                                   List<QuestionStat> hardest, List<QuestionRow> questionRows,
                                                   long traps, int min, long wrongTimed, long fastWrong) {
        List<String> out = new ArrayList<>();
        if (summary.answers() == 0) {
            out.add("Nenhuma resposta de aluno no período com esses filtros.");
            return out;
        }
        out.add(String.format(Locale.ROOT, "%s de %s, com %s%% de acerto no geral.",
            plural(summary.answers(), "resposta", "respostas"), plural(summary.students(), "aluno", "alunos"),
            fmt1(summary.accuracyPct())));

        subjects.stream()
            .filter(s -> s.answers() >= MIN_SUBJECT_ANSWERS_FOR_FINDING && s.accuracyPct() != null)
            .findFirst()
            .ifPresent(s -> out.add(String.format(Locale.ROOT,
                "%s é a disciplina com menor acerto: %s%% em %s respostas.",
                s.subject(), fmt1(s.accuracyPct()), fmt(s.answers()))));

        if (!hardest.isEmpty()) {
            QuestionStat q = hardest.get(0);
            String trap = q.topWrongLabel() != null && q.topWrongPct() != null && q.topWrongPct() >= 30
                ? String.format(Locale.ROOT, "; a alternativa %s engana %s%% dos alunos", q.topWrongLabel(), fmt1(q.topWrongPct()))
                : "";
            out.add(String.format(Locale.ROOT, "A questão mais errada (%s, %s) tem %s%% de acerto%s.",
                q.questionCode(), q.subject() == null ? "sem disciplina" : q.subject(), fmt1(q.accuracyPct()), trap));
        }
        if (traps > 0) {
            out.add(String.format(Locale.ROOT,
                "Em %s uma alternativa errada é mais marcada que a certa: pegadinha forte ou gabarito a conferir.",
                plural(traps, "questão", "questões")));
        }

        long easyHard = questionRows.stream().filter(q -> "HARDER".equals(calibration(q)) && "EASY".equals(q.difficulty())).count();
        long hardEasy = questionRows.stream().filter(q -> "EASIER".equals(calibration(q)) && "HARD".equals(q.difficulty())).count();
        if (easyHard + hardEasy > 0) {
            out.add(String.format(Locale.ROOT,
                "%s como Fácil %s menos de 50%% de acerto e %s como Difícil %s de 70%%: vale revisar a dificuldade cadastrada.",
                plural(easyHard, "questão marcada", "questões marcadas"), easyHard == 1 ? "tem" : "têm",
                plural(hardEasy, "questão marcada", "questões marcadas"), hardEasy == 1 ? "passa" : "passam"));
        }

        if (wrongTimed >= MIN_SUBJECT_ANSWERS_FOR_FINDING) {
            double p = fastWrong * 100.0 / wrongTimed;
            if (p >= 10) {
                out.add(String.format(Locale.ROOT,
                    "No simulado, %s%% dos erros saem em menos de %d s: sinal de chute ou de desistência na questão.",
                    fmt1(round1(p)), FAST_SECONDS));
            }
        }
        if (questionRows.isEmpty()) {
            out.add(String.format(Locale.ROOT,
                "Nenhuma questão tem %d+ respostas ainda; diminua o mínimo para ver o ranking de questões.", min));
        }
        return out;
    }

    // ─── Por que não viram Premium ──────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ConversionInsightsResponse conversion(int days) {
        Instant now = Instant.now();
        List<UserFunnelRow> users = queries.userFunnel(since(days), now.minus(Duration.ofDays(30)));
        long total = users.size();
        List<UserFunnelRow> payers = users.stream().filter(AdminInsightsService::paid).toList();
        List<UserFunnelRow> nonPayers = users.stream().filter(u -> !paid(u)).toList();

        ConversionSummary summary = new ConversionSummary(
            total, payers.size(), users.stream().filter(UserFunnelRow::payingNow).count(),
            pct(payers.size(), total), medianDaysToConvert(payers),
            payers.stream().filter(u -> !u.payingNow()).count(),
            users.stream().filter(u -> u.courtesyNow() && !u.payingNow()).count());

        List<FunnelStep> funnel = funnel(users);
        List<ComparisonRow> comparison = comparison(payers, nonPayers);
        List<FrictionRow> friction = friction(users);
        List<SegmentRow> byOrigin = segments(users, u -> List.of(originLabel(u.signupSource())));
        List<SegmentRow> byPlatform = segments(users, AdminInsightsService::platformLabels);
        List<SegmentRow> bySection = segments(users, u -> List.of(sectionLabel(u.preferredExamType())));

        List<EngagedFreeUser> engaged = nonPayers.stream()
            .filter(u -> !u.courtesyNow() && u.answers30d() > 0)
            .sorted(Comparator.comparingLong(UserFunnelRow::answers30d).reversed()
                .thenComparing(Comparator.comparingLong(UserFunnelRow::activeDays30d).reversed()))
            .limit(15)
            .map(u -> new EngagedFreeUser(u.userId().toString(), u.name(), u.email(), u.answers30d(),
                u.activeDays30d(), u.lastSeenAt(), originLabel(u.signupSource()), platformLabels(u).get(0)))
            .toList();

        EventsInsight events = events(since(days));
        List<String> findings = conversionFindings(summary, funnel, payers, nonPayers, friction, byOrigin);
        findings.addAll(eventFindings(events));
        return new ConversionInsightsResponse(findings, summary, funnel, comparison, friction,
            byOrigin, byPlatform, bySection, engaged, Math.max(days, 0), events);
    }

    // ─── Eventos de navegação (Camada 2) ────────────────────────────────────────

    private EventsInsight events(Instant since) {
        EventCoverageRow cov = queries.eventCoverage(since);
        PurchaseFunnelRow f = queries.purchaseFunnel(since);
        List<FunnelStep> purchase = new ArrayList<>();
        long[] counts = {f.paywall(), f.plans(), f.planCheckout(), f.paidAfterCheckout()};
        String[][] steps = {
            {"paywall", "Viu um limite do Free"},
            {"plans", "Abriu a tela de planos"},
            {"checkout", "Começou a assinar (foi ao pagamento)"},
            {"paid", "Assinou depois de começar"}};
        for (int i = 0; i < steps.length; i++) {
            // As duas primeiras etapas são independentes (dá para abrir os planos sem ver limite).
            Double drop = i < 2 || counts[i - 1] == 0 || counts[i] > counts[i - 1] ? null : pct(counts[i - 1] - counts[i], counts[i - 1]);
            purchase.add(new FunnelStep(steps[i][0], steps[i][1], counts[i], null, drop));
        }
        List<PlanSourceRow> sources = queries.planSources(since).stream()
            .map(r -> new PlanSourceRow(r.source(), sourceLabel(r.source()), r.viewers(), r.checkouts(), r.paid(),
                pct(r.checkouts(), r.viewers()), pct(r.paid(), r.viewers())))
            .sorted(Comparator.comparingLong(PlanSourceRow::viewers).reversed())
            .toList();
        List<PaywallRow> paywalls = queries.paywalls(since).stream()
            .map(r -> new PaywallRow(r.reason(), reasonLabel(r.reason()), r.shown(), r.openedPlans(), r.startedCheckout(),
                pct(r.openedPlans(), r.shown()), pct(r.startedCheckout(), r.shown())))
            .sorted(Comparator.comparingLong(PaywallRow::shown).reversed())
            .toList();
        return new EventsInsight(cov.collectingSince(), cov.users(), cov.visitors(), purchase, f.coinCheckout(),
            sources, paywalls);
    }

    private static List<String> eventFindings(EventsInsight e) {
        List<String> out = new ArrayList<>();
        if (e.collectingSince() == null) {
            out.add("A medição de navegação acabou de começar: os dados aparecem conforme os alunos que aceitaram os cookies usam o site.");
            return out;
        }
        long plans = e.purchaseFunnel().get(1).users();
        long checkout = e.purchaseFunnel().get(2).users();
        long paid = e.purchaseFunnel().get(3).users();
        if (plans >= MIN_EVENTS_FOR_FINDING) {
            out.add(String.format(Locale.ROOT,
                "Pela medição: %s%% de quem abre a tela de planos vai ao pagamento%s.",
                fmt1(pct(checkout, plans)),
                checkout > 0 ? String.format(Locale.ROOT, ", e %s%% de quem vai conclui a assinatura", fmt1(pct(paid, checkout))) : ""));
        }
        e.planSources().stream()
            .filter(r -> r.viewers() >= MIN_EVENTS_FOR_FINDING && r.checkouts() > 0)
            .max(Comparator.comparingDouble(r -> r.checkoutPct() == null ? 0 : r.checkoutPct()))
            .ifPresent(r -> out.add(String.format(Locale.ROOT,
                "A visita aos planos que mais leva ao pagamento vem de \"%s\": %s%% começam a assinar.",
                r.label(), fmt1(r.checkoutPct()))));
        e.paywalls().stream()
            .filter(r -> r.shown() >= MIN_EVENTS_FOR_FINDING)
            .min(Comparator.comparingDouble(r -> r.openedPct() == null ? 0 : r.openedPct()))
            .ifPresent(r -> out.add(String.format(Locale.ROOT,
                "Depois de \"%s\", só %s%% abrem a tela de planos: é o limite que menos vira oportunidade de venda.",
                r.label(), fmt1(r.openedPct()))));
        return out;
    }

    /** Rótulo em português da origem da visita aos planos ({@code from}). */
    static String sourceLabel(String source) {
        return switch (source == null ? "" : source) {
            case "score_locked" -> "Nota bloqueada no resultado do simulado";
            case "score_locked_review" -> "Nota bloqueada na revisão";
            case "score_locked_list" -> "Nota bloqueada na lista de simulados";
            case "no_coins" -> "Sem moedas para o simulado";
            case "no_hearts" -> "Sem corações na Trilha";
            case "trilha_premium" -> "Trilha exclusiva do Premium";
            case "trilha_filters" -> "Filtros da Trilha (Premium)";
            case "ads" -> "Remover anúncios";
            case "topbar" -> "Menu do topo";
            case "topbar_coins" -> "Saldo de moedas no topo";
            case "perfil" -> "Perfil";
            case "landing" -> "Página inicial (visitante)";
            case "direto", "" -> "Direto / sem origem";
            default -> source;
        };
    }

    /** Rótulo em português do motivo do paywall ({@code reason}). */
    static String reasonLabel(String reason) {
        return switch (reason == null ? "" : reason) {
            case "score_locked" -> "Nota do simulado bloqueada";
            case "no_coins" -> "Sem moedas para iniciar simulado";
            case "no_hearts" -> "Acabaram os corações";
            case "trilha_premium" -> "Trilha exclusiva do Premium";
            default -> reason == null || reason.isBlank() ? "Outro" : reason;
        };
    }

    static boolean paid(UserFunnelRow u) {
        return u.firstPaidAt() != null;
    }

    /** Sentiu algum limite do Free: nota bloqueada, simulado pago com moedas, sem corações ou vídeo premiado. */
    static boolean hitFreeLimit(UserFunnelRow u) {
        return lockedScore(u) || u.simuladoCoinSpends() > 0 || ranOutOfHearts(u) || u.adRewards() > 0;
    }

    /** Concluiu simulado enquanto era Free (antes do 1º pagamento) → viu a nota borrada. */
    private static boolean lockedScore(UserFunnelRow u) {
        return u.firstFinishedAt() != null && (u.firstPaidAt() == null || u.firstFinishedAt().isBefore(u.firstPaidAt()));
    }

    private static boolean ranOutOfHearts(UserFunnelRow u) {
        return u.heartsPurchases() > 0 || u.heartsAdRewards() > 0;
    }

    private static List<FunnelStep> funnel(List<UserFunnelRow> users) {
        // ladder = etapas de ativação em sequência: só nelas a "perda" para a etapa anterior faz sentido.
        record Step(String key, String label, boolean ladder, Predicate<UserFunnelRow> test) {}
        List<Step> steps = List.of(
            new Step("signup", "Criou a conta", true, u -> true),
            new Step("email", "Confirmou o e-mail", true, UserFunnelRow::emailVerified),
            new Step("onboarding", "Escolheu o foco (onboarding)", true, UserFunnelRow::onboardingCompleted),
            new Step("first_answer", "Respondeu a 1ª questão", true, u -> u.answers() > 0),
            new Step("three_days", "Estudou em 3+ dias diferentes", true, u -> u.activeDays() >= 3),
            new Step("simulado", "Concluiu um simulado", true, u -> u.simuladosFinished() > 0),
            new Step("free_limit", "Sentiu um limite do Free", false, AdminInsightsService::hitFreeLimit),
            new Step("paid", "Virou Premium (pagou)", false, AdminInsightsService::paid));
        long total = users.size();
        List<FunnelStep> out = new ArrayList<>();
        Long previous = null;
        for (Step s : steps) {
            long n = users.stream().filter(s.test()).count();
            Double drop = !s.ladder() || previous == null || previous == 0 || n > previous
                ? null : pct(previous - n, previous);
            out.add(new FunnelStep(s.key(), s.label(), n, pct(n, total), drop));
            previous = n;
        }
        return out;
    }

    private static List<ComparisonRow> comparison(List<UserFunnelRow> payers, List<UserFunnelRow> nonPayers) {
        List<ComparisonRow> rows = new ArrayList<>();
        rows.add(avgRow("Questões respondidas na 1ª semana", payers, nonPayers, UserFunnelRow::answers7d));
        rows.add(avgRow("Dias ativos na 1ª semana", payers, nonPayers, UserFunnelRow::activeDays7d));
        rows.add(shareRow("Iniciaram simulado na 1ª semana", payers, nonPayers, u -> u.simuladosStarted7d() > 0));
        rows.add(shareRow("Confirmaram o e-mail", payers, nonPayers, UserFunnelRow::emailVerified));
        rows.add(shareRow("Concluíram o onboarding", payers, nonPayers, UserFunnelRow::onboardingCompleted));
        rows.add(shareRow("Sentiram um limite do Free", payers, nonPayers, AdminInsightsService::hitFreeLimit));
        rows.add(avgRow("Questões respondidas (total)", payers, nonPayers, UserFunnelRow::answers));
        rows.add(avgRow("Dias ativos (total)", payers, nonPayers, UserFunnelRow::activeDays));
        return rows;
    }

    private static ComparisonRow avgRow(String label, List<UserFunnelRow> a, List<UserFunnelRow> b,
                                        ToDoubleFunction<UserFunnelRow> f) {
        return new ComparisonRow(label, avg(a, f), avg(b, f), "");
    }

    private static ComparisonRow shareRow(String label, List<UserFunnelRow> a, List<UserFunnelRow> b,
                                          Predicate<UserFunnelRow> p) {
        return new ComparisonRow(label, share(a, p), share(b, p), "%");
    }

    private static List<FrictionRow> friction(List<UserFunnelRow> users) {
        record Signal(String key, String label, Predicate<UserFunnelRow> test) {}
        List<Signal> signals = List.of(
            new Signal("locked_score", "Viu a nota do simulado bloqueada", AdminInsightsService::lockedScore),
            new Signal("simulado_coins", "Pagou simulado com moedas", u -> u.simuladoCoinSpends() > 0),
            new Signal("hearts", "Ficou sem corações na Trilha", AdminInsightsService::ranOutOfHearts),
            new Signal("rewarded_ad", "Assistiu vídeo para ganhar recompensa", u -> u.adRewards() > 0),
            new Signal("coin_purchase", "Comprou moedas com dinheiro", u -> u.coinPurchases() > 0),
            new Signal("none", "Nunca bateu em limite do Free", u -> !hitFreeLimit(u)));
        long total = users.size();
        return signals.stream().map(s -> {
            List<UserFunnelRow> group = users.stream().filter(s.test()).toList();
            return new FrictionRow(s.key(), s.label(), group.size(), pct(group.size(), total),
                pct(group.stream().filter(AdminInsightsService::paid).count(), group.size()));
        }).toList();
    }

    private static List<SegmentRow> segments(List<UserFunnelRow> users,
                                             java.util.function.Function<UserFunnelRow, List<String>> keys) {
        Map<String, long[]> acc = new LinkedHashMap<>();
        for (UserFunnelRow u : users) {
            for (String k : keys.apply(u)) {
                long[] c = acc.computeIfAbsent(k, x -> new long[2]);
                c[0]++;
                if (paid(u)) c[1]++;
            }
        }
        return acc.entrySet().stream()
            .map(e -> new SegmentRow(e.getKey(), e.getValue()[0], e.getValue()[1], pct(e.getValue()[1], e.getValue()[0])))
            .sorted(Comparator.comparingLong(SegmentRow::users).reversed())
            .limit(12)
            .toList();
    }

    static String originLabel(String source) {
        return source == null || source.isBlank() ? "Direto / sem origem" : source.trim();
    }

    static List<String> platformLabels(UserFunnelRow u) {
        if (u.platforms() == null || u.platforms().isBlank()) return List.of("Sem registro");
        List<String> out = new ArrayList<>();
        for (String p : u.platforms().split(",")) {
            String label = switch (p.trim()) {
                case "APP" -> "App";
                case "WEB_MOBILE" -> "Site no celular";
                case "WEB_DESKTOP" -> "Site no computador";
                default -> p.trim();
            };
            if (!out.contains(label)) out.add(label);
        }
        return out;
    }

    static String sectionLabel(String preferred) {
        if (preferred == null || preferred.isBlank()) return "Não escolheu";
        StudySection s = StudySection.resolve(preferred);
        return s == null ? preferred : s.label();
    }

    private static Double medianDaysToConvert(List<UserFunnelRow> payers) {
        List<Double> days = payers.stream()
            .filter(u -> u.createdAt() != null && u.firstPaidAt() != null)
            .map(u -> Math.max(0, Duration.between(u.createdAt(), u.firstPaidAt()).toHours() / 24.0))
            .sorted()
            .toList();
        if (days.isEmpty()) return null;
        int n = days.size();
        double m = n % 2 == 1 ? days.get(n / 2) : (days.get(n / 2 - 1) + days.get(n / 2)) / 2;
        return round1(m);
    }

    private static List<String> conversionFindings(ConversionSummary s, List<FunnelStep> funnel,
                                                   List<UserFunnelRow> payers, List<UserFunnelRow> nonPayers,
                                                   List<FrictionRow> friction, List<SegmentRow> byOrigin) {
        List<String> out = new ArrayList<>();
        if (s.users() == 0) {
            out.add("Nenhum cadastro no período.");
            return out;
        }
        out.add(String.format(Locale.ROOT, "%s%% dos alunos cadastrados no período viraram Premium (%s de %s).",
            fmt1(s.conversionPct()), fmt(s.payers()), fmt(s.users())));

        // Maior perda da jornada (antes do pagamento, onde a decisão de produto atua).
        funnel.stream()
            .filter(f -> f.dropFromPrevious() != null)
            .max(Comparator.comparingDouble(FunnelStep::dropFromPrevious))
            .filter(f -> f.dropFromPrevious() > 0)
            .ifPresent(f -> out.add(String.format(Locale.ROOT,
                "A maior perda da jornada é em \"%s\": %s%% de quem chegou na etapa anterior para aí.",
                f.label(), fmt1(f.dropFromPrevious()))));

        if (!payers.isEmpty() && !nonPayers.isEmpty()) {
            out.add(String.format(Locale.ROOT,
                "Na 1ª semana, quem virou Premium respondeu em média %s questões; quem não virou, %s.",
                fmt1(avg(payers, UserFunnelRow::answers7d)), fmt1(avg(nonPayers, UserFunnelRow::answers7d))));
        }

        FrictionRow none = friction.stream().filter(f -> "none".equals(f.key())).findFirst().orElse(null);
        long hitUsers = s.users() - (none == null ? 0 : none.users());
        if (none != null && hitUsers > 0 && none.users() > 0 && s.payers() > 0) {
            long hitPayers = payers.stream().filter(AdminInsightsService::hitFreeLimit).count();
            out.add(String.format(Locale.ROOT,
                "Quem bateu em algum limite do Free converte %s%%; quem nunca bateu, %s%%.",
                fmt1(pct(hitPayers, hitUsers)), fmt1(none.conversionPct())));
        }

        // Só compara origens quando há mais de uma com amostra suficiente.
        List<SegmentRow> comparableOrigins = byOrigin.stream()
            .filter(o -> o.users() >= SEGMENT_MIN_USERS_FOR_FINDING).toList();
        comparableOrigins.stream()
            .filter(o -> comparableOrigins.size() > 1 && o.payers() > 0)
            .max(Comparator.comparingDouble(o -> o.conversionPct() == null ? 0 : o.conversionPct()))
            .ifPresent(o -> out.add(String.format(Locale.ROOT, "A origem que mais converte é \"%s\": %s%% (%d de %d).",
                o.label(), fmt1(o.conversionPct()), o.payers(), o.users())));

        if (s.medianDaysToConvert() != null) {
            out.add(String.format(Locale.ROOT, "Do cadastro ao primeiro pagamento passam, na mediana, %s dias.",
                fmt1(s.medianDaysToConvert())));
        }

        long engaged = nonPayers.stream().filter(u -> !u.courtesyNow() && u.answers30d() >= ENGAGED_ANSWERS_30D).count();
        if (engaged > 0) {
            out.add(String.format(Locale.ROOT,
                "%s %d+ questões nos últimos 30 dias: são os melhores candidatos a uma oferta.",
                plural(engaged, "aluno Free respondeu", "alunos Free responderam"), ENGAGED_ANSWERS_30D));
        }
        if (s.payers() == 0) {
            out.add("Ainda não há pagantes neste recorte: compare quem chega mais longe na jornada para achar o gargalo.");
        }
        return out;
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private static Instant since(int days) {
        return days <= 0 ? Instant.EPOCH : Instant.now().minus(Duration.ofDays(Math.min(days, 3650)));
    }

    private static String normalizeSource(String source) {
        if (source == null) return InsightsQueries.SOURCE_ALL;
        return switch (source.trim().toUpperCase(Locale.ROOT)) {
            case InsightsQueries.SOURCE_SIMULADO -> InsightsQueries.SOURCE_SIMULADO;
            case InsightsQueries.SOURCE_TRILHA -> InsightsQueries.SOURCE_TRILHA;
            default -> InsightsQueries.SOURCE_ALL;
        };
    }

    /** Enunciado sem marcação: prioriza a pergunta final (depois do último {@code |t:l|}). */
    static String snippet(String statement) {
        if (statement == null || statement.isBlank()) return null;
        String tail = statement.contains("|t:l|") ? statement.substring(statement.lastIndexOf("|t:l|") + 5) : "";
        String text = clean(tail).length() >= 15 ? clean(tail) : clean(statement);
        if (text.isEmpty()) return null;
        return text.length() <= SNIPPET_LENGTH ? text : text.substring(0, SNIPPET_LENGTH).trim() + "…";
    }

    private static String clean(String s) {
        return s.replaceAll("\\|img\\|.*?\\|/img\\|", " [imagem] ")
            .replaceAll("\\|math\\|(.*?)\\|/math\\|", " $1 ")
            .replaceAll("\\|/?[a-z]+(:[a-z]+)?\\|", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    private static double ratio(long part, long total) {
        return total == 0 ? 0 : (double) part / total;
    }

    static Double pct(long part, long total) {
        return total == 0 ? null : round1(part * 100.0 / total);
    }

    private static Double avg(List<UserFunnelRow> list, ToDoubleFunction<UserFunnelRow> f) {
        return list.isEmpty() ? null : round1(list.stream().mapToDouble(f).average().orElse(0));
    }

    private static Double share(List<UserFunnelRow> list, Predicate<UserFunnelRow> p) {
        return list.isEmpty() ? null : pct(list.stream().filter(p).count(), list.size());
    }

    private static Double round1(Double v) {
        return v == null ? null : Math.round(v * 10.0) / 10.0;
    }

    private static String fmt(long n) {
        return String.format(PT_BR, "%,d", n);
    }

    /** "1 aluno" / "3 alunos" (número no formato brasileiro). */
    private static String plural(long n, String singular, String pluralForm) {
        return fmt(n) + " " + (n == 1 ? singular : pluralForm);
    }

    private static String fmt1(Double v) {
        if (v == null) return "—";
        return v == Math.rint(v) ? String.valueOf(v.longValue()) : String.format(PT_BR, "%.1f", v);
    }
}
