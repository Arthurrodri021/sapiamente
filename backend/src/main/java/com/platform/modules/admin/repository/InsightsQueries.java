package com.platform.modules.admin.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Consultas agregadas (SQL nativo, somente leitura) da área "Inteligência" do admin.
 *
 * <p>Respostas vêm de duas fontes: simulado ({@code attempt_answers}) e Trilha
 * ({@code roleta_session_answers}). Contas com role ADMIN ficam de fora — são testes e
 * distorceriam os números. A lógica de negócio (achados, funil, rankings) fica no serviço,
 * para ser testável sem banco.
 */
@Repository
@RequiredArgsConstructor
public class InsightsQueries {

    public static final String SOURCE_ALL = "ALL";
    public static final String SOURCE_SIMULADO = "SIMULADO";
    public static final String SOURCE_TRILHA = "TRILHA";

    private static final String NOT_ADMIN = """
        NOT EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.role_id = ur.role_id
                    WHERE ur.user_id = %s AND r.name = 'ADMIN')""";

    private final NamedParameterJdbcTemplate jdbc;

    // ─── Linhas ─────────────────────────────────────────────────────────────────

    public record SummaryRow(long answers, long students, long questions, long correct, Double avgTime) {}

    public record SubjectRow(
        String subject, long answers, long students, long correct,
        long easyN, long easyC, long mediumN, long mediumC, long hardN, long hardC,
        Double timeCorrect, Double timeWrong, long wrongTimed, long fastWrong
    ) {}

    public record QuestionRow(
        UUID questionId, UUID examId, String questionCode, String examName, String subject,
        String difficulty, String questionType, long answers, long correct, Double avgTime
    ) {}

    /** Quantas vezes cada alternativa foi marcada (só alternativas marcadas ao menos uma vez). */
    public record OptionCountRow(UUID questionId, UUID optionId, long count) {}

    public record OptionRow(UUID questionId, UUID optionId, String label, boolean correct, int position) {}

    public record StatementRow(UUID questionId, String statement) {}

    /** Uma linha por aluno do recorte, com tudo o que a análise de conversão precisa. */
    public record UserFunnelRow(
        UUID userId, String name, String email, Instant createdAt, boolean emailVerified,
        String signupSource, boolean onboardingCompleted, String preferredExamType,
        long answers, long answers7d, long answers30d,
        long activeDays, long activeDays7d, long activeDays30d,
        long simuladosStarted, long simuladosStarted7d, long simuladosFinished, Instant firstFinishedAt,
        long simuladoCoinSpends, long heartsPurchases, long coinPurchases,
        long adRewards, long heartsAdRewards,
        Instant firstPaidAt, boolean payingNow, boolean courtesyNow,
        String platforms, Instant lastSeenAt
    ) {}

    /** Cobertura dos eventos no período: desde quando há coleta e quem gerou eventos. */
    public record EventCoverageRow(Instant collectingSince, long users, long visitors) {}

    /** Funil de compra pelos eventos: pessoas distintas em cada etapa. */
    public record PurchaseFunnelRow(long paywall, long plans, long planCheckout, long paidAfterCheckout, long coinCheckout) {}

    public record PaywallEventRow(String reason, long shown, long openedPlans, long startedCheckout) {}

    public record PlanSourceRow(String source, long viewers, long checkouts, long paid) {}

    public record SimuladoExitRow(long exits, long pauses, long leaves, Double avgAnswered, Double avgProgressPct) {}

    // ─── Onde os alunos mais erram ──────────────────────────────────────────────

    public SummaryRow summary(Instant since, String source, String examType) {
        String sql = answersCte(source) + """
            SELECT COUNT(*) AS answers,
                   COUNT(DISTINCT ans.user_id) AS students,
                   COUNT(DISTINCT ans.question_id) AS questions,
                   COUNT(*) FILTER (WHERE ans.correct) AS correct,
                   AVG(ans.time_s) FILTER (WHERE ans.time_s > 0) AS avg_time
              FROM ans
              JOIN questions q ON q.question_id = ans.question_id
              JOIN exams e ON e.exam_id = q.exam_id
             WHERE (:examType = '' OR e.exam_type = :examType)
            """;
        return jdbc.queryForObject(sql, params(since, examType), (rs, i) -> new SummaryRow(
            rs.getLong("answers"), rs.getLong("students"), rs.getLong("questions"),
            rs.getLong("correct"), nullableDouble(rs, "avg_time")));
    }

    public List<SubjectRow> subjects(Instant since, String source, String examType, int fastSeconds) {
        String sql = answersCte(source) + """
            SELECT COALESCE(NULLIF(TRIM(q.subject), ''), 'Sem disciplina') AS subject,
                   COUNT(*) AS answers,
                   COUNT(DISTINCT ans.user_id) AS students,
                   COUNT(*) FILTER (WHERE ans.correct) AS correct,
                   COUNT(*) FILTER (WHERE q.difficulty = 'EASY') AS easy_n,
                   COUNT(*) FILTER (WHERE q.difficulty = 'EASY' AND ans.correct) AS easy_c,
                   COUNT(*) FILTER (WHERE q.difficulty = 'MEDIUM') AS medium_n,
                   COUNT(*) FILTER (WHERE q.difficulty = 'MEDIUM' AND ans.correct) AS medium_c,
                   COUNT(*) FILTER (WHERE q.difficulty = 'HARD') AS hard_n,
                   COUNT(*) FILTER (WHERE q.difficulty = 'HARD' AND ans.correct) AS hard_c,
                   AVG(ans.time_s) FILTER (WHERE ans.time_s > 0 AND ans.correct) AS time_correct,
                   AVG(ans.time_s) FILTER (WHERE ans.time_s > 0 AND NOT ans.correct) AS time_wrong,
                   COUNT(*) FILTER (WHERE ans.time_s > 0 AND NOT ans.correct) AS wrong_timed,
                   COUNT(*) FILTER (WHERE ans.time_s > 0 AND ans.time_s < :fast AND NOT ans.correct) AS fast_wrong
              FROM ans
              JOIN questions q ON q.question_id = ans.question_id
              JOIN exams e ON e.exam_id = q.exam_id
             WHERE (:examType = '' OR e.exam_type = :examType)
             GROUP BY 1
            """;
        return jdbc.query(sql, params(since, examType).addValue("fast", fastSeconds), (rs, i) -> new SubjectRow(
            rs.getString("subject"), rs.getLong("answers"), rs.getLong("students"), rs.getLong("correct"),
            rs.getLong("easy_n"), rs.getLong("easy_c"), rs.getLong("medium_n"), rs.getLong("medium_c"),
            rs.getLong("hard_n"), rs.getLong("hard_c"),
            nullableDouble(rs, "time_correct"), nullableDouble(rs, "time_wrong"),
            rs.getLong("wrong_timed"), rs.getLong("fast_wrong")));
    }

    /** Acerto por questão, só das questões com pelo menos {@code minAnswers} respostas. */
    public List<QuestionRow> questions(Instant since, String source, String examType, int minAnswers) {
        String sql = answersCte(source) + """
            SELECT q.question_id, q.exam_id, q.question_code, e.name AS exam_name, q.subject, q.difficulty,
                   CAST(q.question_type AS VARCHAR) AS question_type,
                   COUNT(*) AS answers,
                   COUNT(*) FILTER (WHERE ans.correct) AS correct,
                   AVG(ans.time_s) FILTER (WHERE ans.time_s > 0) AS avg_time
              FROM ans
              JOIN questions q ON q.question_id = ans.question_id
              JOIN exams e ON e.exam_id = q.exam_id
             WHERE (:examType = '' OR e.exam_type = :examType)
             GROUP BY q.question_id, e.exam_id
            HAVING COUNT(*) >= :minAnswers
            """;
        return jdbc.query(sql, params(since, examType).addValue("minAnswers", minAnswers), (rs, i) -> new QuestionRow(
            rs.getObject("question_id", UUID.class), rs.getObject("exam_id", UUID.class),
            rs.getString("question_code"), rs.getString("exam_name"), rs.getString("subject"),
            rs.getString("difficulty"), rs.getString("question_type"),
            rs.getLong("answers"), rs.getLong("correct"), nullableDouble(rs, "avg_time")));
    }

    /** Contagem por alternativa marcada (base para achar a alternativa errada que mais engana). */
    public List<OptionCountRow> optionCounts(Instant since, String source, String examType) {
        String sql = answersCte(source) + """
            SELECT ans.question_id, ans.selected_option_id AS option_id, COUNT(*) AS cnt
              FROM ans
              JOIN questions q ON q.question_id = ans.question_id
              JOIN exams e ON e.exam_id = q.exam_id
             WHERE (:examType = '' OR e.exam_type = :examType)
             GROUP BY ans.question_id, ans.selected_option_id
            """;
        return jdbc.query(sql, params(since, examType), (rs, i) -> new OptionCountRow(
            rs.getObject("question_id", UUID.class), rs.getObject("option_id", UUID.class), rs.getLong("cnt")));
    }

    public List<OptionRow> options(Collection<UUID> questionIds) {
        if (questionIds.isEmpty()) return List.of();
        String sql = """
            SELECT question_id, answer_id, label, is_correct, position
              FROM answers WHERE question_id IN (:ids) ORDER BY question_id, position
            """;
        return jdbc.query(sql, new MapSqlParameterSource("ids", questionIds), (rs, i) -> new OptionRow(
            rs.getObject("question_id", UUID.class), rs.getObject("answer_id", UUID.class),
            rs.getString("label"), rs.getBoolean("is_correct"), rs.getInt("position")));
    }

    public List<StatementRow> statements(Collection<UUID> questionIds) {
        if (questionIds.isEmpty()) return List.of();
        return jdbc.query("SELECT question_id, statement FROM questions WHERE question_id IN (:ids)",
            new MapSqlParameterSource("ids", questionIds),
            (rs, i) -> new StatementRow(rs.getObject("question_id", UUID.class), rs.getString("statement")));
    }

    public List<String> examTypes() {
        return jdbc.queryForList("""
            SELECT DISTINCT exam_type FROM exams
             WHERE exam_type IS NOT NULL AND exam_type <> '' ORDER BY exam_type
            """, new MapSqlParameterSource(), String.class);
    }

    // ─── Por que não viram Premium ──────────────────────────────────────────────

    /**
     * Uma linha por aluno cadastrado desde {@code since}: atividade (total, 1ª semana e últimos
     * 30 dias), simulados, sinais de limite do Free (moedas, corações, vídeos), pagamento e
     * plataformas. "Pagou" = assinatura de plano pago que não seja cortesia do admin.
     */
    public List<UserFunnelRow> userFunnel(Instant since, Instant since30) {
        String sql = """
            WITH cohort AS (
                SELECT u.user_id, u.name, u.email, u.created_at, u.email_verified_at, u.signup_source
                  FROM users u
                 WHERE u.created_at >= :since AND %s
            ),
            act AS (
                SELECT ea.user_id, aa.answered_at
                  FROM attempt_answers aa JOIN exam_attempts ea ON ea.id = aa.attempt_id
                UNION ALL
                SELECT rs.user_id, ra.answered_at
                  FROM roleta_session_answers ra JOIN roleta_sessions rs ON rs.id = ra.session_id
            ),
            act_u AS (
                SELECT a.user_id,
                       COUNT(*) AS answers,
                       COUNT(*) FILTER (WHERE a.answered_at < c.created_at + INTERVAL '7 days') AS answers_7d,
                       COUNT(*) FILTER (WHERE a.answered_at >= :since30) AS answers_30d,
                       COUNT(DISTINCT CAST(a.answered_at AT TIME ZONE 'America/Sao_Paulo' AS DATE)) AS active_days,
                       COUNT(DISTINCT CAST(a.answered_at AT TIME ZONE 'America/Sao_Paulo' AS DATE))
                           FILTER (WHERE a.answered_at < c.created_at + INTERVAL '7 days') AS active_days_7d,
                       COUNT(DISTINCT CAST(a.answered_at AT TIME ZONE 'America/Sao_Paulo' AS DATE))
                           FILTER (WHERE a.answered_at >= :since30) AS active_days_30d
                  FROM act a JOIN cohort c ON c.user_id = a.user_id
                 GROUP BY a.user_id
            ),
            sim AS (
                SELECT ea.user_id,
                       COUNT(*) AS started,
                       COUNT(*) FILTER (WHERE ea.started_at < c.created_at + INTERVAL '7 days') AS started_7d,
                       COUNT(*) FILTER (WHERE ea.status = 'FINISHED') AS finished,
                       MIN(ea.finished_at) FILTER (WHERE ea.status = 'FINISHED') AS first_finished_at
                  FROM exam_attempts ea JOIN cohort c ON c.user_id = ea.user_id
                 GROUP BY ea.user_id
            ),
            coins AS (
                SELECT ct.user_id,
                       COUNT(*) FILTER (WHERE ct.type = 'SIMULADO_SPEND') AS sim_spend,
                       COUNT(*) FILTER (WHERE ct.type = 'HEARTS_PURCHASE') AS hearts_buy,
                       COUNT(*) FILTER (WHERE ct.type = 'PURCHASE') AS coin_purchase
                  FROM coin_transactions ct JOIN cohort c ON c.user_id = ct.user_id
                 GROUP BY ct.user_id
            ),
            ads AS (
                SELECT ar.user_id,
                       COUNT(*) AS ad_rewards,
                       COUNT(*) FILTER (WHERE ar.reward_type = 'HEARTS') AS hearts_ads
                  FROM ad_reward_events ar JOIN cohort c ON c.user_id = ar.user_id
                 GROUP BY ar.user_id
            ),
            subs AS (
                SELECT s.user_id,
                       MIN(s.started_at) FILTER (WHERE s.provider <> 'ADMIN' AND s.status <> 'PENDING') AS first_paid_at,
                       BOOL_OR(s.provider <> 'ADMIN' AND s.status = 'ACTIVE'
                               AND (s.expires_at IS NULL OR s.expires_at > now())) AS paying_now,
                       BOOL_OR(s.provider = 'ADMIN' AND s.status = 'ACTIVE'
                               AND (s.expires_at IS NULL OR s.expires_at > now())) AS courtesy_now
                  FROM subscriptions s JOIN cohort c ON c.user_id = s.user_id
                 WHERE s.plan_id <> 'free'
                 GROUP BY s.user_id
            ),
            plat AS (
                SELECT p.user_id,
                       STRING_AGG(p.platform, ',' ORDER BY p.last_seen_at DESC) AS platforms,
                       MAX(p.last_seen_at) AS last_seen
                  FROM user_platform_access p JOIN cohort c ON c.user_id = p.user_id
                 GROUP BY p.user_id
            )
            SELECT c.user_id, c.name, c.email, c.created_at, c.email_verified_at, c.signup_source,
                   COALESCE(pref.onboarding_completed, FALSE) AS onboarding_completed,
                   pref.preferred_exam_type,
                   COALESCE(act_u.answers, 0) AS answers, COALESCE(act_u.answers_7d, 0) AS answers_7d,
                   COALESCE(act_u.answers_30d, 0) AS answers_30d,
                   COALESCE(act_u.active_days, 0) AS active_days, COALESCE(act_u.active_days_7d, 0) AS active_days_7d,
                   COALESCE(act_u.active_days_30d, 0) AS active_days_30d,
                   COALESCE(sim.started, 0) AS sim_started, COALESCE(sim.started_7d, 0) AS sim_started_7d,
                   COALESCE(sim.finished, 0) AS sim_finished, sim.first_finished_at,
                   COALESCE(coins.sim_spend, 0) AS sim_spend, COALESCE(coins.hearts_buy, 0) AS hearts_buy,
                   COALESCE(coins.coin_purchase, 0) AS coin_purchase,
                   COALESCE(ads.ad_rewards, 0) AS ad_rewards, COALESCE(ads.hearts_ads, 0) AS hearts_ads,
                   subs.first_paid_at,
                   COALESCE(subs.paying_now, FALSE) AS paying_now,
                   COALESCE(subs.courtesy_now, FALSE) AS courtesy_now,
                   plat.platforms, plat.last_seen
              FROM cohort c
              LEFT JOIN user_preferences pref ON pref.user_id = c.user_id
              LEFT JOIN act_u ON act_u.user_id = c.user_id
              LEFT JOIN sim   ON sim.user_id   = c.user_id
              LEFT JOIN coins ON coins.user_id = c.user_id
              LEFT JOIN ads   ON ads.user_id   = c.user_id
              LEFT JOIN subs  ON subs.user_id  = c.user_id
              LEFT JOIN plat  ON plat.user_id  = c.user_id
            """.formatted(NOT_ADMIN.formatted("u.user_id"));
        MapSqlParameterSource p = new MapSqlParameterSource()
            .addValue("since", Timestamp.from(since))
            .addValue("since30", Timestamp.from(since30));
        return jdbc.query(sql, p, (rs, i) -> new UserFunnelRow(
            rs.getObject("user_id", UUID.class), rs.getString("name"), rs.getString("email"),
            instant(rs, "created_at"), rs.getTimestamp("email_verified_at") != null,
            rs.getString("signup_source"), rs.getBoolean("onboarding_completed"), rs.getString("preferred_exam_type"),
            rs.getLong("answers"), rs.getLong("answers_7d"), rs.getLong("answers_30d"),
            rs.getLong("active_days"), rs.getLong("active_days_7d"), rs.getLong("active_days_30d"),
            rs.getLong("sim_started"), rs.getLong("sim_started_7d"), rs.getLong("sim_finished"),
            instant(rs, "first_finished_at"),
            rs.getLong("sim_spend"), rs.getLong("hearts_buy"), rs.getLong("coin_purchase"),
            rs.getLong("ad_rewards"), rs.getLong("hearts_ads"),
            instant(rs, "first_paid_at"), rs.getBoolean("paying_now"), rs.getBoolean("courtesy_now"),
            rs.getString("platforms"), instant(rs, "last_seen")));
    }

    // ─── Eventos de navegação (Camada 2) ────────────────────────────────────────

    public EventCoverageRow eventCoverage(Instant since) {
        String sql = eventsCte() + """
            SELECT (SELECT MIN(created_at) FROM analytics_events) AS collecting_since,
                   COUNT(DISTINCT ev.who) FILTER (WHERE ev.who NOT LIKE 'anon:%') AS users,
                   COUNT(DISTINCT ev.who) FILTER (WHERE ev.who LIKE 'anon:%') AS visitors
              FROM ev
            """;
        return jdbc.queryForObject(sql, eventParams(since), (rs, i) -> new EventCoverageRow(
            instant(rs, "collecting_since"), rs.getLong("users"), rs.getLong("visitors")));
    }

    public PurchaseFunnelRow purchaseFunnel(Instant since) {
        String sql = eventsCte() + """
            , first_checkout AS (
                SELECT ev.who, MIN(ev.created_at) AS at FROM ev
                 WHERE ev.event = 'checkout_started' AND ev.properties ->> 'kind' = 'plan'
                 GROUP BY ev.who
            )
            SELECT (SELECT COUNT(DISTINCT who) FROM ev WHERE event = 'paywall_shown') AS paywall,
                   (SELECT COUNT(DISTINCT who) FROM ev WHERE event = 'plans_viewed') AS plans,
                   (SELECT COUNT(*) FROM first_checkout) AS plan_checkout,
                   (SELECT COUNT(*) FROM first_checkout fc WHERE %s) AS paid_after,
                   (SELECT COUNT(DISTINCT who) FROM ev
                     WHERE event = 'checkout_started' AND properties ->> 'kind' = 'coins') AS coin_checkout
            """.formatted(paidSince("fc.who", "fc.at"));
        return jdbc.queryForObject(sql, eventParams(since), (rs, i) -> new PurchaseFunnelRow(
            rs.getLong("paywall"), rs.getLong("plans"), rs.getLong("plan_checkout"),
            rs.getLong("paid_after"), rs.getLong("coin_checkout")));
    }

    /** Por motivo de paywall: quantos viram e, depois disso, abriram os planos / começaram a assinar. */
    public List<PaywallEventRow> paywalls(Instant since) {
        String sql = eventsCte() + """
            , shown AS (
                SELECT ev.who, COALESCE(ev.properties ->> 'reason', 'outro') AS reason, MIN(ev.created_at) AS at
                  FROM ev WHERE ev.event = 'paywall_shown'
                 GROUP BY ev.who, COALESCE(ev.properties ->> 'reason', 'outro')
            )
            SELECT s.reason, COUNT(*) AS shown,
                   COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM ev p WHERE p.who = s.who
                                    AND p.event = 'plans_viewed' AND p.created_at >= s.at)) AS opened_plans,
                   COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM ev c WHERE c.who = s.who
                                    AND c.event = 'checkout_started' AND c.created_at >= s.at)) AS started_checkout
              FROM shown s
             GROUP BY s.reason
            """;
        return jdbc.query(sql, eventParams(since), (rs, i) -> new PaywallEventRow(
            rs.getString("reason"), rs.getLong("shown"), rs.getLong("opened_plans"), rs.getLong("started_checkout")));
    }

    /** Por origem da visita aos planos: quem viu, quem começou a assinar e quem pagou depois. */
    public List<PlanSourceRow> planSources(Instant since) {
        String sql = eventsCte() + """
            , viewed AS (
                SELECT ev.who, COALESCE(ev.properties ->> 'from', 'direto') AS source, MIN(ev.created_at) AS at
                  FROM ev WHERE ev.event = 'plans_viewed'
                 GROUP BY ev.who, COALESCE(ev.properties ->> 'from', 'direto')
            )
            SELECT v.source, COUNT(*) AS viewers,
                   COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM ev c WHERE c.who = v.who
                                    AND c.event = 'checkout_started' AND c.properties ->> 'kind' = 'plan'
                                    AND c.created_at >= v.at)) AS checkouts,
                   COUNT(*) FILTER (WHERE %s) AS paid
              FROM viewed v
             GROUP BY v.source
            """.formatted(paidSince("v.who", "v.at"));
        return jdbc.query(sql, eventParams(since), (rs, i) -> new PlanSourceRow(
            rs.getString("source"), rs.getLong("viewers"), rs.getLong("checkouts"), rs.getLong("paid")));
    }

    public SimuladoExitRow simuladoExits(Instant since) {
        String sql = eventsCte() + """
            SELECT COUNT(*) AS exits,
                   COUNT(*) FILTER (WHERE ev.properties ->> 'reason' = 'pause') AS pauses,
                   COUNT(*) FILTER (WHERE ev.properties ->> 'reason' = 'leave') AS leaves,
                   AVG(CAST(ev.properties ->> 'answered' AS NUMERIC)) AS avg_answered,
                   AVG(100.0 * CAST(ev.properties ->> 'answered' AS NUMERIC)
                       / NULLIF(CAST(ev.properties ->> 'total' AS NUMERIC), 0)) AS avg_progress
              FROM ev WHERE ev.event = 'simulado_exit'
            """;
        return jdbc.queryForObject(sql, eventParams(since), (rs, i) -> new SimuladoExitRow(
            rs.getLong("exits"), rs.getLong("pauses"), rs.getLong("leaves"),
            nullableDouble(rs, "avg_answered"), nullableDouble(rs, "avg_progress")));
    }

    /**
     * CTE {@code ev}: eventos do período (sem admins) com a "pessoa" resolvida — o id da conta, ou o
     * da conta que o mesmo navegador usou depois (visitante que se cadastrou), ou o id anônimo.
     */
    private static String eventsCte() {
        return """
            WITH link AS (
                SELECT anonymous_id, MIN(CAST(user_id AS VARCHAR)) AS uid
                  FROM analytics_events
                 WHERE user_id IS NOT NULL AND anonymous_id IS NOT NULL
                 GROUP BY anonymous_id
            ),
            ev AS (
                SELECT COALESCE(CAST(e.user_id AS VARCHAR), l.uid, 'anon:' || e.anonymous_id) AS who,
                       e.event, e.properties, e.created_at
                  FROM analytics_events e
                  LEFT JOIN link l ON l.anonymous_id = e.anonymous_id
                 WHERE e.created_at >= :since
                   AND (e.user_id IS NULL OR %s)
            )
            """.formatted(NOT_ADMIN.formatted("e.user_id"));
    }

    /** "Essa pessoa (conta) pagou um plano depois de {@code at}" — cortesia do admin não conta. */
    private static String paidSince(String who, String at) {
        return """
            %1$s NOT LIKE 'anon:%%' AND EXISTS (
                SELECT 1 FROM subscriptions s
                 WHERE CAST(s.user_id AS VARCHAR) = %1$s AND s.plan_id <> 'free'
                   AND s.provider <> 'ADMIN' AND s.status <> 'PENDING' AND s.started_at >= %2$s)""".formatted(who, at);
    }

    private static MapSqlParameterSource eventParams(Instant since) {
        return new MapSqlParameterSource("since", Timestamp.from(since));
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    /** CTE {@code ans}: respostas de alunos (sem admins) desde {@code :since}, das fontes escolhidas. */
    private static String answersCte(String source) {
        String simulado = """
            SELECT aa.question_id, aa.selected_option_id, aa.is_correct AS correct,
                   aa.time_spent_seconds AS time_s, ea.user_id
              FROM attempt_answers aa JOIN exam_attempts ea ON ea.id = aa.attempt_id
             WHERE aa.answered_at >= :since AND %s
            """.formatted(NOT_ADMIN.formatted("ea.user_id"));
        String trilha = """
            SELECT ra.question_id, ra.selected_option_id, ra.correct,
                   CAST(NULL AS INTEGER) AS time_s, rs.user_id
              FROM roleta_session_answers ra JOIN roleta_sessions rs ON rs.id = ra.session_id
             WHERE ra.answered_at >= :since AND %s
            """.formatted(NOT_ADMIN.formatted("rs.user_id"));
        String body = switch (source) {
            case SOURCE_SIMULADO -> simulado;
            case SOURCE_TRILHA -> trilha;
            default -> simulado + " UNION ALL " + trilha;
        };
        return "WITH ans AS (" + body + ")\n";
    }

    private static MapSqlParameterSource params(Instant since, String examType) {
        return new MapSqlParameterSource()
            .addValue("since", Timestamp.from(since))
            .addValue("examType", examType == null ? "" : examType);
    }

    private static Double nullableDouble(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
