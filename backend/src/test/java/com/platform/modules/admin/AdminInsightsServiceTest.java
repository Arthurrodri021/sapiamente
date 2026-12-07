package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminInsightsDtos.FrictionRow;
import com.platform.modules.admin.dto.AdminInsightsDtos.FunnelStep;
import com.platform.modules.admin.dto.AdminInsightsDtos.QuestionStat;
import com.platform.modules.admin.dto.AdminInsightsDtos.SegmentRow;
import com.platform.modules.admin.repository.InsightsQueries;
import com.platform.modules.admin.repository.InsightsQueries.EventCoverageRow;
import com.platform.modules.admin.repository.InsightsQueries.OptionCountRow;
import com.platform.modules.admin.repository.InsightsQueries.OptionRow;
import com.platform.modules.admin.repository.InsightsQueries.PaywallEventRow;
import com.platform.modules.admin.repository.InsightsQueries.PlanSourceRow;
import com.platform.modules.admin.repository.InsightsQueries.PurchaseFunnelRow;
import com.platform.modules.admin.repository.InsightsQueries.QuestionRow;
import com.platform.modules.admin.repository.InsightsQueries.SimuladoExitRow;
import com.platform.modules.admin.repository.InsightsQueries.StatementRow;
import com.platform.modules.admin.repository.InsightsQueries.SubjectRow;
import com.platform.modules.admin.repository.InsightsQueries.SummaryRow;
import com.platform.modules.admin.repository.InsightsQueries.UserFunnelRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminInsightsServiceTest {

    @Mock InsightsQueries queries;

    @InjectMocks AdminInsightsService service;

    // ─── Onde os alunos mais erram ──────────────────────────────────────────────

    @Test
    void difficultiesRanksSubjectsAndQuestionsAndFindsTrapsAndMiscalibration() {
        UUID exam = UUID.randomUUID();
        UUID trap = UUID.randomUUID();      // fácil, 20% de acerto, alternativa B engana 60%
        UUID fine = UUID.randomUUID();      // média, 70% de acerto
        UUID multi = UUID.randomUUID();     // múltipla: sem distribuição de alternativas
        UUID trapA = UUID.randomUUID(), trapB = UUID.randomUUID(), trapC = UUID.randomUUID();
        UUID fineA = UUID.randomUUID(), fineB = UUID.randomUUID();

        when(queries.summary(any(), eq("ALL"), eq(""))).thenReturn(new SummaryRow(70, 12, 3, 31, 85.0));
        when(queries.subjects(any(), eq("ALL"), eq(""), anyInt())).thenReturn(List.of(
            new SubjectRow("Matemática", 40, 10, 28, 10, 9, 20, 14, 10, 5, 90.0, 60.0, 12, 6),
            new SubjectRow("Física", 30, 8, 9, 10, 2, 10, 4, 10, 3, 80.0, 30.0, 21, 3)));
        when(queries.questions(any(), eq("ALL"), eq(""), eq(10))).thenReturn(List.of(
            new QuestionRow(fine, exam, "Q_FINE", "ENEM 2025", "Matemática", "MEDIUM", "single", 20, 14, 70.0),
            new QuestionRow(trap, exam, "Q_TRAP", "ENEM 2025", "Física", "EASY", "single", 30, 6, 40.0),
            new QuestionRow(multi, exam, "Q_MULTI", "ENEM 2025", "Física", "HARD", "multiple", 20, 11, null)));
        when(queries.optionCounts(any(), eq("ALL"), eq(""))).thenReturn(List.of(
            new OptionCountRow(trap, trapA, 6), new OptionCountRow(trap, trapB, 18), new OptionCountRow(trap, trapC, 6),
            new OptionCountRow(fine, fineA, 14), new OptionCountRow(fine, fineB, 6)));
        when(queries.options(any())).thenReturn(List.of(
            new OptionRow(trap, trapA, "A", true, 0), new OptionRow(trap, trapB, "B", false, 1),
            new OptionRow(trap, trapC, "C", false, 2),
            new OptionRow(fine, fineA, "A", true, 0), new OptionRow(fine, fineB, "B", false, 1)));
        when(queries.statements(any())).thenReturn(List.of(
            new StatementRow(trap, "|t:t|Texto base longo.|t:l||math|v = d/t|/math| Qual é a velocidade média do carro?")));
        when(queries.examTypes()).thenReturn(List.of("ENEM"));
        when(queries.simuladoExits(any())).thenReturn(new SimuladoExitRow(6, 2, 4, 8.0, 40.0));

        var r = service.difficulties(30, "all", null, null);

        // Disciplina com menor acerto primeiro.
        assertThat(r.subjects()).extracting("subject").containsExactly("Física", "Matemática");
        assertThat(r.subjects().get(0).accuracyPct()).isEqualTo(30.0);
        assertThat(r.subjects().get(0).area()).isEqualTo("EXATAS");
        assertThat(r.subjects().get(1).fastWrongPct()).isEqualTo(50.0);

        // Questão mais errada primeiro, com a alternativa que mais engana.
        QuestionStat hardest = r.hardestQuestions().get(0);
        assertThat(hardest.questionCode()).isEqualTo("Q_TRAP");
        assertThat(hardest.accuracyPct()).isEqualTo(20.0);
        assertThat(hardest.correctLabel()).isEqualTo("A");
        assertThat(hardest.topWrongLabel()).isEqualTo("B");
        assertThat(hardest.topWrongPct()).isEqualTo(60.0);
        assertThat(hardest.options()).hasSize(3);
        assertThat(hardest.snippet()).isEqualTo("v = d/t Qual é a velocidade média do carro?");

        // Múltipla escolha não mostra distribuição (a resposta guarda só a 1ª marcada).
        QuestionStat multiStat = r.hardestQuestions().stream()
            .filter(q -> q.questionCode().equals("Q_MULTI")).findFirst().orElseThrow();
        assertThat(multiStat.options()).isEmpty();

        // Fácil com 20% de acerto = mais difícil que o cadastrado.
        assertThat(r.miscalibrated()).extracting("questionCode").containsExactly("Q_TRAP");
        assertThat(r.miscalibrated().get(0).calibration()).isEqualTo("HARDER");

        assertThat(r.findings()).anyMatch(f -> f.startsWith("Física é a disciplina com menor acerto"));
        assertThat(r.findings()).anyMatch(f -> f.contains("alternativa B engana 60%"));
        assertThat(r.findings()).anyMatch(f -> f.startsWith("Em 1 questão uma alternativa errada"));
        assertThat(r.findings()).anyMatch(f -> f.contains("dos erros saem em menos de 20 s"));
        assertThat(r.minAnswers()).isEqualTo(10);
        assertThat(r.exits().leaves()).isEqualTo(4);
        assertThat(r.findings()).anyMatch(f -> f.startsWith("6 saídas do simulado sem finalizar; em média o aluno sai com 40%"));
    }

    @Test
    void difficultiesWithoutAnswersSaysSoAndNormalizesFilters() {
        when(queries.summary(any(), eq("TRILHA"), eq("ENEM"))).thenReturn(new SummaryRow(0, 0, 0, 0, null));
        when(queries.subjects(any(), eq("TRILHA"), eq("ENEM"), anyInt())).thenReturn(List.of());
        when(queries.questions(any(), eq("TRILHA"), eq("ENEM"), eq(1))).thenReturn(List.of());
        when(queries.optionCounts(any(), anyString(), anyString())).thenReturn(List.of());
        when(queries.options(any())).thenReturn(List.of());
        when(queries.statements(any())).thenReturn(List.of());
        when(queries.examTypes()).thenReturn(List.of());
        when(queries.simuladoExits(any())).thenReturn(new SimuladoExitRow(0, 0, 0, null, null));

        var r = service.difficulties(7, " trilha ", " ENEM ", 0);

        assertThat(r.summary().accuracyPct()).isNull();
        assertThat(r.findings()).containsExactly("Nenhuma resposta de aluno no período com esses filtros.");
        assertThat(r.minAnswers()).isEqualTo(1);
    }

    @Test
    void calibrationFlagsOnlyQuestionsOutsideTheExpectedBand() {
        UUID id = UUID.randomUUID();
        assertThat(AdminInsightsService.calibration(q(id, "EASY", 10, 4))).isEqualTo("HARDER");
        assertThat(AdminInsightsService.calibration(q(id, "EASY", 10, 6))).isNull();
        assertThat(AdminInsightsService.calibration(q(id, "HARD", 10, 8))).isEqualTo("EASIER");
        assertThat(AdminInsightsService.calibration(q(id, "MEDIUM", 10, 2))).isEqualTo("HARDER");
        assertThat(AdminInsightsService.calibration(q(id, "MEDIUM", 10, 5))).isNull();
    }

    @Test
    void snippetStripsMarkupAndFallsBackToTheBeginning() {
        assertThat(AdminInsightsService.snippet("|img|Q1.jpg|/img||t:l|Curto")).isEqualTo("[imagem] Curto");
        assertThat(AdminInsightsService.snippet(null)).isNull();
        assertThat(AdminInsightsService.snippet("x".repeat(400))).hasSize(161).endsWith("…");
    }

    // ─── Por que não viram Premium ──────────────────────────────────────────────

    @Test
    void conversionBuildsSummaryFunnelFrictionSegmentsAndEngagedFreeList() {
        Instant now = Instant.now();
        List<UserFunnelRow> rows = new ArrayList<>();
        // Pagante: ativo, bateu no limite (nota bloqueada antes de pagar), pagou 4 dias depois de cadastrar.
        rows.add(user("Paga", now.minus(Duration.ofDays(10)), true, true, "instagram", "APP,WEB_DESKTOP",
            120, 60, 40, 6, 4, 3, 1, 2, now.minus(Duration.ofDays(8)), 1, 0, 0, 0, 0,
            now.minus(Duration.ofDays(6)), true, false));
        // Free muito ativo: sem corações (vídeo), nunca pagou.
        rows.add(user("Free ativo", now.minus(Duration.ofDays(20)), true, true, null, "WEB_MOBILE",
            300, 30, 90, 9, 2, 7, 0, 0, null, 0, 0, 0, 3, 2, null, false, false));
        // Free parado: só criou a conta.
        rows.add(user("Parado", now.minus(Duration.ofDays(5)), false, false, null, null,
            0, 0, 0, 0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, null, false, false));
        // Cortesia do admin: Premium mas não conta como conversão nem entra na lista de Free.
        rows.add(user("Cortesia", now.minus(Duration.ofDays(30)), true, true, "instagram", "APP",
            50, 10, 50, 3, 1, 3, 0, 0, null, 0, 0, 0, 0, 0, null, false, true));
        when(queries.userFunnel(any(), any())).thenReturn(rows);
        when(queries.eventCoverage(any())).thenReturn(new EventCoverageRow(now.minus(Duration.ofDays(3)), 20, 15));
        when(queries.purchaseFunnel(any())).thenReturn(new PurchaseFunnelRow(30, 20, 5, 2, 1));
        when(queries.planSources(any())).thenReturn(List.of(
            new PlanSourceRow("score_locked", 10, 4, 2), new PlanSourceRow("topbar", 8, 1, 0)));
        when(queries.paywalls(any())).thenReturn(List.of(
            new PaywallEventRow("score_locked", 12, 9, 4), new PaywallEventRow("no_hearts", 10, 1, 0)));

        var r = service.conversion(90);

        assertThat(r.summary().users()).isEqualTo(4);
        assertThat(r.summary().payers()).isEqualTo(1);
        assertThat(r.summary().payingNow()).isEqualTo(1);
        assertThat(r.summary().conversionPct()).isEqualTo(25.0);
        assertThat(r.summary().courtesy()).isEqualTo(1);
        assertThat(r.summary().medianDaysToConvert()).isEqualTo(4.0);

        FunnelStep firstAnswer = r.funnel().stream().filter(f -> f.key().equals("first_answer")).findFirst().orElseThrow();
        assertThat(firstAnswer.users()).isEqualTo(3);
        FunnelStep paid = r.funnel().get(r.funnel().size() - 1);
        assertThat(paid.key()).isEqualTo("paid");
        assertThat(paid.users()).isEqualTo(1);
        assertThat(paid.dropFromPrevious()).as("etapa fora da sequência não tem perda").isNull();

        FrictionRow locked = r.friction().stream().filter(f -> f.key().equals("locked_score")).findFirst().orElseThrow();
        assertThat(locked.users()).isEqualTo(1);
        assertThat(locked.conversionPct()).isEqualTo(100.0);
        FrictionRow none = r.friction().stream().filter(f -> f.key().equals("none")).findFirst().orElseThrow();
        assertThat(none.users()).isEqualTo(2);
        assertThat(none.conversionPct()).isEqualTo(0.0);

        SegmentRow insta = r.byOrigin().stream().filter(s -> s.label().equals("instagram")).findFirst().orElseThrow();
        assertThat(insta.users()).isEqualTo(2);
        assertThat(insta.conversionPct()).isEqualTo(50.0);
        assertThat(r.byOrigin()).extracting("label").contains("Direto / sem origem");
        assertThat(r.byPlatform()).extracting("label").contains("App", "Site no celular", "Site no computador", "Sem registro");

        assertThat(r.engagedFree()).extracting("name").containsExactly("Free ativo");
        assertThat(r.engagedFree().get(0).platform()).isEqualTo("Site no celular");

        assertThat(r.findings()).anyMatch(f -> f.startsWith("25% dos alunos cadastrados no período viraram Premium"));
        assertThat(r.findings()).anyMatch(f -> f.startsWith("Na 1ª semana, quem virou Premium respondeu em média 60"));
        assertThat(r.findings()).anyMatch(f -> f.startsWith("1 aluno Free respondeu 50+ questões"));
        assertThat(r.days()).isEqualTo(90);

        // Camada 2 (eventos): funil de compra, origem das visitas aos planos e efeito de cada paywall.
        var ev = r.events();
        assertThat(ev.trackedUsers()).isEqualTo(20);
        assertThat(ev.purchaseFunnel()).extracting("users").containsExactly(30L, 20L, 5L, 2L);
        assertThat(ev.purchaseFunnel().get(2).dropFromPrevious()).isEqualTo(75.0);
        assertThat(ev.purchaseFunnel().get(1).dropFromPrevious()).isNull();
        assertThat(ev.planSources().get(0).label()).isEqualTo("Nota bloqueada no resultado do simulado");
        assertThat(ev.planSources().get(0).checkoutPct()).isEqualTo(40.0);
        assertThat(ev.paywalls()).extracting("label").containsExactly("Nota do simulado bloqueada", "Acabaram os corações");
        assertThat(r.findings()).anyMatch(f -> f.startsWith("Pela medição: 25% de quem abre a tela de planos vai ao pagamento, e 40%"));
        assertThat(r.findings()).anyMatch(f -> f.contains("vem de \"Nota bloqueada no resultado do simulado\": 40%"));
        assertThat(r.findings()).anyMatch(f -> f.startsWith("Depois de \"Acabaram os corações\", só 10%"));
    }

    @Test
    void conversionWithNoSignupsSaysSo() {
        when(queries.userFunnel(any(), any())).thenReturn(List.of());
        when(queries.eventCoverage(any())).thenReturn(new EventCoverageRow(null, 0, 0));
        when(queries.purchaseFunnel(any())).thenReturn(new PurchaseFunnelRow(0, 0, 0, 0, 0));
        when(queries.planSources(any())).thenReturn(List.of());
        when(queries.paywalls(any())).thenReturn(List.of());

        var r = service.conversion(0);

        assertThat(r.summary().users()).isZero();
        assertThat(r.summary().conversionPct()).isNull();
        assertThat(r.findings()).first().isEqualTo("Nenhum cadastro no período.");
        assertThat(r.findings()).anyMatch(f -> f.startsWith("A medição de navegação acabou de começar"));
        assertThat(r.events().collectingSince()).isNull();
        assertThat(r.engagedFree()).isEmpty();
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private static QuestionRow q(UUID id, String difficulty, long answers, long correct) {
        return new QuestionRow(id, UUID.randomUUID(), "C", "Prova", "Matemática", difficulty, "single", answers, correct, null);
    }

    @SuppressWarnings("java:S107")
    private static UserFunnelRow user(String name, Instant createdAt, boolean emailVerified, boolean onboarding,
                                      String source, String platforms,
                                      long answers, long answers7d, long answers30d,
                                      long activeDays, long activeDays7d, long activeDays30d,
                                      long simStarted7d, long simFinished, Instant firstFinishedAt,
                                      long simCoinSpends, long heartsPurchases, long coinPurchases,
                                      long adRewards, long heartsAds,
                                      Instant firstPaidAt, boolean payingNow, boolean courtesyNow) {
        return new UserFunnelRow(UUID.randomUUID(), name, name.toLowerCase() + "@x.com", createdAt, emailVerified,
            source, onboarding, "ENEM", answers, answers7d, answers30d, activeDays, activeDays7d, activeDays30d,
            simStarted7d + simFinished, simStarted7d, simFinished, firstFinishedAt,
            simCoinSpends, heartsPurchases, coinPurchases, adRewards, heartsAds,
            firstPaidAt, payingNow, courtesyNow, platforms, createdAt);
    }
}
