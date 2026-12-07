import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { Router } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { forkJoin, Observable, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { SimuladosService } from './simulados.service';
import { AttemptSummary, ExamSummary, FinishAttemptResponse } from './simulados.model';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { NotificationService } from '../../core/services/notification.service';
import { UserService } from '../../core/services/user.service';
import { AuthService } from '../../core/services/auth.service';
import { RewardService } from '../../core/services/reward.service';
import { MascotLoaderComponent } from '../../shared/components/mascot-loader/mascot-loader.component';
import { RfComboComponent, RfComboOption } from '../../shared/components/rf-combo/rf-combo.component';
import { AdSlotComponent } from '../../shared/components/ad-slot/ad-slot.component';
import { VignetteService } from '../../core/services/vignette.service';
import { AD_SLOTS } from '../../core/config/ad-slots';
import { AnalyticsService } from '../../core/services/analytics.service';

/** Rótulos das seções (Tipo) — espelha o StudySection do backend. */
const SECTION_LABELS: Record<string, string> = {
  VESTIBULAR: 'Vestibular', CONCURSO: 'Concurso', OAB: 'OAB', RESIDENCIA: 'Residência',
};

/** Regex dos diacríticos combinantes (U+0300–U+036F) — remove acentos após NFD. */
const DIACRITICS = new RegExp('[\\u0300-\\u036f]', 'g');

/** Normaliza texto p/ busca: minúsculas + sem acentos. */
function norm(v: string | number | null | undefined): string {
  return (v ?? '').toString().toLowerCase().normalize('NFD').replace(DIACRITICS, '');
}

@Component({
  selector: 'app-simulados',
  standalone: true,
  imports: [CommonModule, FormsModule, LottieIconComponent, MascotLoaderComponent, RfComboComponent, AdSlotComponent],
  templateUrl: './simulados.component.html',
  styleUrl: './simulados.component.scss',
})
export class SimuladosComponent implements OnInit {
  /** Ids dos blocos do AdSense (vazio = placeholder) — ver core/config/ad-slots.ts. */
  protected readonly adSlots = AD_SLOTS;
  private router = inject(Router);
  private analytics = inject(AnalyticsService);
  private service = inject(SimuladosService);
  private notify = inject(NotificationService);
  private userService = inject(UserService);
  private auth = inject(AuthService);
  private vignette = inject(VignetteService);
  protected rewards = inject(RewardService);

  /** Login tardio: visitante vê o catálogo; iniciar/continuar leva ao login. */
  get isLoggedIn(): boolean {
    return this.auth.isAuthenticated();
  }

  /** Mensagem padrão de saldo insuficiente ao iniciar um simulado (plano Free). */
  private readonly INSUFFICIENT_COINS_MSG =
    'Moedas insuficientes, compre ou ganhe mais moedas ou assine o premium para utilizar dos serviços sem limite';

  exams = signal<ExamSummary[]>([]);
  inProgressAttempt = signal<AttemptSummary | null>(null);
  inProgressAttempts = signal<AttemptSummary[]>([]);
  completedAttempts = signal<AttemptSummary[]>([]);

  /** Nota (TRI/estimada) por tentativa concluída — carregada sob demanda ao abrir "Concluídos". */
  private results = signal<Record<string, FinishAttemptResponse>>({});
  private resultsLoaded = false;

  /** Só o plano gratuito vê anúncios (Premium nunca). Robusto a maiúsc/minúsc. */
  get isFreePlan(): boolean {
    return String(this.userService.currentProfile()?.plan ?? 'free').toLowerCase() === 'free';
  }

  /** CTA de conversão: nota ofuscada no plano Free (ver locked em AttemptSummary). */
  goToPlanos(): void {
    this.router.navigate(['/planos'], { queryParams: { from: 'score_locked_list' } });
  }

  /** Tentativa em andamento para uma prova (se houver) — define Continuar vs Iniciar. */
  ongoingFor(examId: string): AttemptSummary | undefined {
    return this.inProgressAttempts().find(a => a.examId === examId);
  }
  loading = signal(true);
  starting = signal<string | null>(null);

  /** Língua estrangeira escolhida por prova (provas com seleção). Default: inglês. */
  langChoice = signal<Record<string, 'en' | 'es'>>({});

  /** Língua escolhida no card de uma prova (default inglês). */
  langOf(examId: string): 'en' | 'es' {
    return this.langChoice()[examId] ?? 'en';
  }

  setLang(examId: string, language: 'en' | 'es'): void {
    this.langChoice.update(m => ({ ...m, [examId]: language }));
  }

  /**
   * Abas exclusivas da lista: Simulados (só os disponíveis para fazer) /
   * Em andamento (iniciados e não terminados) / Concluídos (provas finalizadas).
   */
  listFilter = signal<'simulados' | 'andamento' | 'concluidos'>('simulados');

  setListFilter(f: 'simulados' | 'andamento' | 'concluidos'): void {
    this.listFilter.set(f);
    // Só busca a nota (TRI/estimada) das provas concluídas quando a aba é aberta (lazy).
    if (f === 'concluidos') this.loadResults();
  }

  /**
   * Carrega a nota de cada tentativa concluída (uma vez) via GET /attempts/{id}/result — a
   * listagem não traz TRI, então a nota do card vem daqui. Falha por item não quebra a lista.
   */
  private loadResults(): void {
    if (this.resultsLoaded) return;
    const finished = this.completedAttempts();
    if (!finished.length) return;
    this.resultsLoaded = true;
    const calls: Record<string, Observable<FinishAttemptResponse | null>> = {};
    for (const a of finished) {
      calls[a.id] = this.service.getAttemptResult(a.id).pipe(catchError(() => of(null)));
    }
    forkJoin(calls).subscribe(map => {
      const clean: Record<string, FinishAttemptResponse> = {};
      for (const [id, r] of Object.entries(map)) if (r) clean[id] = r;
      this.results.set(clean);
    });
  }

  /** Rótulo legível da área do ENEM (código dos microdados) — igual à tela de revisão. */
  private areaLabel(code: string): string {
    const map: Record<string, string> = {
      CN: 'Ciências da Natureza', CH: 'Ciências Humanas',
      LC: 'Linguagens e Códigos', MT: 'Matemática', GERAL: 'Geral',
    };
    return map[code] ?? code;
  }

  /**
   * Nota exibida no card concluído: TRI **por área** que o aluno fez (uma linha por área) quando
   * aplicada; senão a faixa estimada do ENEM (/1000); senão nada (o percentual já aparece como
   * "Taxa"). `est` marca a estimativa (borda tracejada) — igual à tela de revisão "Sua nota".
   */
  triCardFor(attempt: AttemptSummary):
    { label: string; hint: string; est: boolean; areas: { name: string; score: string }[]; value: string } | null {
    const res = this.results()[attempt.id];
    if (!res) return null;
    const tri = res.triResult;
    if (tri?.applied && tri.areas?.length) {
      const calibrated = tri.areas.every(a => a.source === 'CALIBRATED' && a.equalized);
      return {
        label: 'Nota TRI por área',
        hint: calibrated ? 'escala INEP' : 'estimativa por área',
        est: !calibrated,
        areas: tri.areas.map(a => ({ name: this.areaLabel(a.area), score: Math.round(a.score).toString() })),
        value: '',
      };
    }
    const sc = res.score;
    if (sc.strategy === 'ENEM_APPROXIMATION' && sc.estimatedScoreMin != null && sc.estimatedScoreMax != null) {
      return {
        label: 'Nota estimada',
        hint: 'faixa ENEM · /1000',
        est: true,
        areas: [],
        value: `${sc.estimatedScoreMin}–${sc.estimatedScoreMax}`,
      };
    }
    return null;
  }

  // ── Filtros da lista de simulados: busca + Prova (família) · Ano · Tipo · Ordem ──
  /** Busca livre inteligente (insensível a acento/caixa, multi-termo). */
  search = signal('');
  provaFilter = signal('todas');
  anoFilter = signal('todos');
  tipoFilter = signal('todos');

  /** Ordenação da lista (crescente/decrescente por nome ou ano). */
  sortMode = signal<'padrao' | 'nome-asc' | 'nome-desc' | 'ano-desc' | 'ano-asc'>('padrao');
  readonly sortOptions: RfComboOption[] = [
    { value: 'padrao', label: 'Padrão' },
    { value: 'nome-asc', label: 'Nome (A → Z)' },
    { value: 'nome-desc', label: 'Nome (Z → A)' },
    { value: 'ano-desc', label: 'Ano (mais novo)' },
    { value: 'ano-asc', label: 'Ano (mais antigo)' },
  ];

  /** Opções de "Prova" = famílias distintas presentes (ENEM uma vez) + Todas. */
  provaOptions = computed<RfComboOption[]>(() => {
    const provas = [...new Set(this.exams().map(e => e.examType).filter(Boolean))].sort();
    return [{ value: 'todas', label: 'Todas' }, ...provas.map(p => ({ value: p, label: p }))];
  });

  /** Opções de "Ano" = anos distintos presentes (desc) + Todos. */
  anoOptions = computed<RfComboOption[]>(() => {
    const anos = [...new Set(this.exams().map(e => e.year).filter((y): y is number => y != null))]
      .sort((a, b) => b - a);
    return [{ value: 'todos', label: 'Todos' }, ...anos.map(y => ({ value: String(y), label: String(y) }))];
  });

  /** Opções de "Tipo" = seções presentes (Vestibular/Concurso/OAB/Residência) + Todos. */
  tipoOptions = computed<RfComboOption[]>(() => {
    const secoes = [...new Set(this.exams().map(e => e.section).filter(Boolean))].sort();
    return [{ value: 'todos', label: 'Todos' },
      ...secoes.map(s => ({ value: s, label: SECTION_LABELS[s] ?? s }))];
  });

  /** Provas visíveis = busca + Prova + Ano + Tipo (AND), depois ordenadas. */
  filteredExams = computed<ExamSummary[]>(() => {
    const prova = this.provaFilter(), ano = this.anoFilter(), tipo = this.tipoFilter();
    const tokens = norm(this.search()).split(/\s+/).filter(Boolean);
    const list = this.exams().filter(e => {
      const hay = norm(`${e.title} ${e.examType} ${e.year} ${SECTION_LABELS[e.section] ?? e.section}`);
      return tokens.every(t => hay.includes(t))
        && (prova === 'todas' || e.examType === prova)
        && (ano === 'todos' || String(e.year) === ano)
        && (tipo === 'todos' || e.section === tipo);
    });
    return this.sortExams(list);
  });

  /** Ordena a lista conforme o modo escolhido (padrão = ordem original do backend). */
  private sortExams(list: ExamSummary[]): ExamSummary[] {
    const mode = this.sortMode();
    if (mode === 'padrao') return list;
    const copy = [...list];
    switch (mode) {
      case 'nome-asc':  return copy.sort((a, b) => norm(a.title).localeCompare(norm(b.title)));
      case 'nome-desc': return copy.sort((a, b) => norm(b.title).localeCompare(norm(a.title)));
      case 'ano-desc':  return copy.sort((a, b) => (b.year ?? 0) - (a.year ?? 0));
      case 'ano-asc':   return copy.sort((a, b) => (a.year ?? 0) - (b.year ?? 0));
      default:          return copy;
    }
  }

  ngOnInit(): void {
    // Saldo de voucher de simulado grátis (PD-4) — só logado (visitante não tem vouchers).
    if (this.isLoggedIn) this.rewards.load(false);
    forkJoin({
      exams: this.service.listExams().pipe(
        catchError(() => of({ items: [] as ExamSummary[], page: 0, size: 0, totalItems: 0, userSectionId: '' }))
      ),
      inProgress: this.service.listAttempts('IN_PROGRESS').pipe(
        catchError(() => of([] as AttemptSummary[]))
      ),
      finished: this.service.listAttempts('FINISHED').pipe(
        catchError(() => of([] as AttemptSummary[]))
      ),
    }).subscribe({
      next: ({ exams, inProgress, finished }) => {
        this.exams.set(exams.items);
        // Tipo pré-selecionado pela seção do onboarding (se houver provas dessa seção).
        const pref = exams.userSectionId;
        if (pref && exams.items.some(e => e.section === pref)) this.tipoFilter.set(pref);
        this.inProgressAttempt.set(inProgress[0] ?? null);
        this.inProgressAttempts.set(inProgress);
        this.completedAttempts.set(finished);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  get featuredExam(): ExamSummary | null {
    return this.exams()[0] ?? null;
  }

  get otherExams(): ExamSummary[] {
    return this.exams();
  }

  startExam(exam: ExamSummary): void {
    if (this.starting()) return;
    // Login tardio: iniciar uma tentativa exige conta — leva ao login voltando para cá.
    if (!this.auth.requireLogin('/simulados')) return;
    // Provas com seleção de língua usam o idioma escolhido no card (default inglês).
    this.doStart(exam, exam.hasLanguageSelection ? this.langOf(exam.id) : undefined);
  }

  private doStart(exam: ExamSummary, language?: 'en' | 'es'): void {
    if (this.starting()) return;
    this.starting.set(exam.id);

    // Vinheta antes de começar (Free) — antes de criar a tentativa, para não consumir o cronômetro.
    this.vignette.show('simuladoStart').then(ok => {
      if (!ok) { this.starting.set(null); return; }
      this.createAttempt(exam, language);
    });
  }

  private createAttempt(exam: ExamSummary, language?: 'en' | 'es'): void {
    this.service.startAttempt(exam.id, language).subscribe({
      next: attempt => {
        // Débito em tempo real: recarrega o perfil para o header atualizar o saldo na hora.
        if (exam.coinCost > 0) {
          this.userService.loadProfile().subscribe();
        }
        this.router.navigate(['/simulados/execucao', attempt.attemptId], {
          state: {
            totalQuestions: attempt.totalQuestions,
            examTitle: attempt.examTitle,
            durationMinutes: attempt.durationMinutes,
          },
        });
      },
      error: (err: HttpErrorResponse) => {
        this.starting.set(null);
        if (err.status === 402) {
          // Saldo insuficiente (Free): alerta + leva para a Loja/Planos.
          this.notify.error(this.INSUFFICIENT_COINS_MSG);
          this.analytics.paywall('no_coins');
          this.router.navigate(['/planos'], { queryParams: { reason: 'coins', from: 'no_coins' } });
        } else {
          this.notify.error('Não foi possível iniciar o simulado.');
        }
      },
    });
  }

  reviewAttempt(attempt: AttemptSummary): void {
    this.router.navigate(['/simulados/revisao', attempt.id], {
      state: {
        totalQuestions: attempt.totalQuestions,
        examTitle: attempt.examTitle,
      },
    });
  }

  continueAttempt(attempt: AttemptSummary): void {
    const exam = this.exams().find(e => e.id === attempt.examId);
    this.router.navigate(['/simulados/execucao', attempt.id], {
      state: {
        totalQuestions: attempt.totalQuestions,
        examTitle: attempt.examTitle,
        durationMinutes: exam?.durationMinutes ?? 0,
        timeRemainingSeconds: attempt.timeRemainingSeconds ?? null,
      },
    });
  }

  examLabel(exam: ExamSummary): string {
    // O ano já aparece como badge (.av-year) e no próprio nome — não repetir no fim do título.
    return exam.title;
  }

  progressPercent(attempt: AttemptSummary): number {
    if (!attempt.totalQuestions) return 0;
    return Math.round((attempt.answeredQuestions / attempt.totalQuestions) * 100);
  }

  formatScore(attempt: AttemptSummary): string {
    return `${attempt.correctAnswers} / ${attempt.totalQuestions}`;
  }

  formatPercent(attempt: AttemptSummary): string {
    return `${attempt.percentage.toFixed(1)}%`;
  }

  /** Troféu conforme a faixa de pontuação já usada no resultado (≥70 alto, 40–69 médio, <40 baixo). */
  trophyFor(percentage: number): string {
    if (percentage >= 70) return 'assets/lottie/trophy.json';
    if (percentage >= 40) return 'assets/lottie/trophy-silver.json';
    return 'assets/lottie/trophy-bronze.json';
  }
}
