import {
  Component,
  inject,
  OnDestroy,
  OnInit,
  signal,
} from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { CommonModule } from '@angular/common';
import { Observable, Subject, take } from 'rxjs';
import { CanLeave } from '../../../core/guards/leave-exam.guard';
import { SimuladosService } from '../simulados.service';
import { UserService } from '../../../core/services/user.service';
import { NotificationService } from '../../../core/services/notification.service';
import { SessionService } from '../../../core/services/session.service';
import { ThemeService } from '../../../core/services/theme.service';
import { AchievementCelebrationService } from '../../../core/services/achievement-celebration.service';
import { DifficultyBreakdown, QuestionResponse, SubjectPerformance, TriResult } from '../simulados.model';
import { FormatTextPipe } from '../../../shared/pipes/format-text.pipe';
import { LottieIconComponent } from '../../../shared/components/lottie-icon/lottie-icon.component';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';
import { AdSlotComponent } from '../../../shared/components/ad-slot/ad-slot.component';
import { VignetteService } from '../../../core/services/vignette.service';
import { AD_SLOTS } from '../../../core/config/ad-slots';
import { AnalyticsService } from '../../../core/services/analytics.service';

@Component({
  selector: 'app-simulado-execucao',
  standalone: true,
  imports: [CommonModule, FormatTextPipe, LottieIconComponent, MascotLoaderComponent, AdSlotComponent],
  templateUrl: './simulado-execucao.component.html',
  styleUrl: './simulado-execucao.component.scss',
})
export class SimuladoExecucaoComponent implements OnInit, OnDestroy, CanLeave {
  /** Ids dos blocos do AdSense (vazio = placeholder) — ver core/config/ad-slots.ts. */
  protected readonly adSlots = AD_SLOTS;
  private route = inject(ActivatedRoute);
  private analytics = inject(AnalyticsService);
  private router = inject(Router);
  private service = inject(SimuladosService);
  private userService = inject(UserService);
  private notify = inject(NotificationService);
  private celebration = inject(AchievementCelebrationService);
  private session = inject(SessionService);
  private theme = inject(ThemeService);
  private vignette = inject(VignetteService);

  /** Só o plano gratuito vê anúncios (Premium nunca). Robusto a maiúsc/minúsc. */
  get isFreePlan(): boolean {
    return String(this.userService.currentProfile()?.plan ?? 'free').toLowerCase() === 'free';
  }

  attemptId!: string;
  examTitle = signal('Simulado');
  totalQuestions = signal(0);
  durationSeconds = signal(0);

  currentQuestion = signal<QuestionResponse | null>(null);
  currentNumber = signal(1);

  // answers[questionNumber] = lista de alternativas marcadas (1 em escolha única, N em múltipla)
  answers = signal<Record<number, string[]>>({});

  secsLeft = signal(0);
  timeExpired = signal(false);
  loading = signal(true);
  finishing = signal(false);
  pausing = signal(false);
  showResult = signal(false);
  resultScore = signal<{
    strategy: string;
    percentage: number;
    correct: number;
    total: number;
    estimatedScoreMin: number | null;
    estimatedScoreMax: number | null;
    coherence: string | null;
    difficultyBreakdown: DifficultyBreakdown | null;
    subjectPerformance: SubjectPerformance[];
    avgTimePerQuestionSeconds: number;
    totalTimeSeconds: number;
    xpEarned: number;
  } | null>(null);

  /** Nota por TRI (quando a prova tem itens calibrados) — exibida com destaque no resultado. */
  triResult = signal<TriResult | null>(null);

  private timerRef?: ReturnType<typeof setInterval>;

  ngOnInit(): void {
    this.attemptId = this.route.snapshot.paramMap.get('attemptId')!;
    // Durante a prova a sessão fica travada viva (renovação silenciosa, sem aviso de
    // inatividade). Só volta às regras normais em Finalizar/Pausar (ou ao sair da tela).
    this.session.beginExam();
    // Fonte única e autoritativa do tempo restante (à prova de F5): o backend
    // calcula pelo snapshot + tempo decorrido. Vale para iniciar, continuar e F5.
    this.service.resumeAttempt(this.attemptId).subscribe({
      next: r => {
        // O servidor encerra a tentativa se o prazo já venceu (voltou depois do tempo).
        // Já está finalizada; volta à lista (aparece em "Concluídos", com a correção disponível).
        if (r.status === 'FINISHED') {
          this.notify.warning('O tempo deste simulado acabou. A tentativa foi finalizada.');
          this.allowLeave = true;
          this.router.navigate(['/simulados']);
          return;
        }
        this.examTitle.set(r.examTitle || 'Simulado');
        this.totalQuestions.set(r.totalQuestions);
        this.durationSeconds.set(r.durationMinutes * 60);
        this.secsLeft.set(r.timeRemainingSeconds);
        this.startTimer();
        this.loadPriorAnswers();
      },
      error: () => {
        // Fallback: ao menos abre a prova (sem tempo confiável).
        this.loadPriorAnswers();
      },
    });
  }

  /** Carrega as respostas já dadas e abre a primeira questão não respondida. */
  private loadPriorAnswers(): void {
    this.service.getAttemptAnswers(this.attemptId).subscribe({
      next: priorAnswers => {
        if (priorAnswers.length > 0) {
          const answerMap: Record<number, string[]> = {};
          priorAnswers.forEach(a => {
            answerMap[a.questionNumber] = a.selectedOptionIds?.length ? a.selectedOptionIds : [a.selectedOptionId];
          });
          this.answers.set(answerMap);

          const total = this.totalQuestions();
          const answered = new Set(priorAnswers.map(a => a.questionNumber));
          let startAt = total;
          for (let i = 1; i <= total; i++) {
            if (!answered.has(i)) { startAt = i; break; }
          }
          this.loadQuestion(startAt > 0 ? startAt : 1);
        } else {
          this.loadQuestion(1);
        }
      },
      error: () => this.loadQuestion(1),
    });
  }

  ngOnDestroy(): void {
    clearInterval(this.timerRef);
    this.resolveLeave(false);
    // Saiu da tela do simulado → a sessão volta às regras normais de expiração.
    this.session.endExam();
  }

  private deadlineMs = 0;
  /** Momento (ms, relógio real) em que a questão atual foi EXIBIDA — base do tempo gasto NELA. */
  private questionShownAt = 0;

  private startTimer(): void {
    if (this.secsLeft() <= 0 && this.durationSeconds() <= 0) return;
    // Deadline absoluto: o restante é calculado pelo RELÓGIO REAL (imune ao
    // throttling de setInterval em segundo plano). A persistência é do servidor
    // (checkpoint no resume) — não há heartbeat do cliente.
    this.deadlineMs = Date.now() + this.secsLeft() * 1000;
    clearInterval(this.timerRef);
    this.timerRef = setInterval(() => {
      const left = Math.max(0, Math.round((this.deadlineMs - Date.now()) / 1000));
      this.secsLeft.set(left);
      if (left <= 0) {
        clearInterval(this.timerRef);
        this.timeExpired.set(true);
        this.notify.warning('Tempo esgotado! Finalizando o simulado…');
        // Tempo acabou → finaliza o simulado (tela de resultado).
        this.finish();
      }
    }, 1000);
  }

  get timerDisplay(): string {
    const s = this.secsLeft();
    const ss = String(s % 60).padStart(2, '0');
    if (this.theme.timeFormat() === 'MINUTES') {
      // "Só minutos": sem segmento de hora — os minutos acumulam além de 60.
      const mm = String(Math.floor(s / 60)).padStart(2, '0');
      return `${mm}:${ss}`;
    }
    const hh = String(Math.floor(s / 3600)).padStart(2, '0');
    const mm = String(Math.floor((s % 3600) / 60)).padStart(2, '0');
    return `${hh}:${mm}:${ss}`;
  }

  get timerWarning(): boolean {
    const d = this.durationSeconds();
    return d > 0 && this.secsLeft() <= 300;
  }

  get answeredCount(): number {
    return Object.values(this.answers()).filter(ids => ids && ids.length > 0).length;
  }

  /** Tipo da questão atual ('multiple' = várias corretas). */
  get isMultiple(): boolean {
    return this.currentQuestion()?.questionType === 'multiple';
  }

  loadQuestion(number: number): void {
    this.loading.set(true);
    this.currentNumber.set(number);

    this.service.getQuestion(this.attemptId, number).subscribe({
      next: q => {
        this.currentQuestion.set(q);
        this.loading.set(false);
        // Marca o início da contagem de tempo desta questão (delta até a resposta).
        this.questionShownAt = Date.now();
        setTimeout(() => (window as any).MathJax?.typesetPromise?.(), 0);
      },
      error: () => this.loading.set(false),
    });
  }

  selectOption(optionId: string): void {
    // Tempo esgotado: não aceita mais marcações (o simulado está sendo encerrado).
    if (this.timeExpired()) return;
    const q = this.currentQuestion();
    if (!q) return;
    const n = this.currentNumber();
    const current = this.answers()[n] ?? [];

    // Única: substitui a marcação. Múltipla: alterna a alternativa no conjunto.
    let next: string[];
    if (this.isMultiple) {
      next = current.includes(optionId) ? current.filter(id => id !== optionId) : [...current, optionId];
    } else {
      next = [optionId];
    }

    this.answers.update(prev => {
      const copy = { ...prev };
      if (next.length === 0) delete copy[n]; else copy[n] = next;
      return copy;
    });

    // Em múltipla, desmarcar tudo deixa a questão "em branco" — não envia conjunto vazio (o backend exige ≥1).
    if (next.length === 0) return;

    // Tempo gasto NESTA questão = intervalo desde que ela foi exibida (pelo relógio real),
    // e não o tempo total decorrido da prova. Funciona também em provas sem duração.
    const elapsed = this.questionShownAt > 0
      ? Math.max(0, Math.round((Date.now() - this.questionShownAt) / 1000))
      : 0;
    this.service.submitAnswer(this.attemptId, q.questionId, next, elapsed).subscribe();
  }

  optClass(optId: string): string {
    return (this.answers()[this.currentNumber()] ?? []).includes(optId) ? 'exo sel' : 'exo';
  }

  goTo(n: number): void {
    const total = this.totalQuestions();
    if (n < 1 || (total > 0 && n > total)) return;
    this.loadQuestion(n);
    this.scrollGridToCurrent();
    this.scrollPageToTop();
  }

  /**
   * Rola a página ao topo ao trocar de questão (Próxima/Pular/prev/grade) — evita o usuário
   * ter que subir manualmente a cada questão. Instantâneo para já mostrar o enunciado novo no topo.
   *
   * Zera TODOS os candidatos a container de rolagem: aqui o scroller real é o `<body>`
   * (`styles.scss`: `html,body { overflow-x: hidden }` + `body { height: 100% }` faz o
   * `overflow-y` computar para `auto`), então `window.scrollTo` sozinho — que age no
   * `document.scrollingElement` (o `<html>`) — não rolava nada no web.
   */
  private scrollPageToTop(): void {
    try { window.scrollTo({ top: 0, left: 0, behavior: 'auto' }); } catch { window.scrollTo(0, 0); }
    const scroller = document.scrollingElement as HTMLElement | null;
    if (scroller) scroller.scrollTop = 0;
    document.documentElement.scrollTop = 0;
    document.body.scrollTop = 0;
  }

  /**
   * Mantém a célula atual visível na grade lateral: quando a navegação passa
   * do limite visível do quadro, ele rola automaticamente (block: nearest
   * rola só o container da grade, sem mover a página).
   */
  private scrollGridToCurrent(): void {
    setTimeout(() => {
      document.querySelector('.exg-grid .exg-cell.cur')
        ?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
    }, 0);
  }

  prev(): void { this.goTo(this.currentNumber() - 1); }
  next(): void { this.goTo(this.currentNumber() + 1); }

  isAnswered(n: number): boolean { return (this.answers()[n] ?? []).length > 0; }
  isCurrent(n: number): boolean  { return n === this.currentNumber(); }

  gcellClass(n: number): string {
    if (this.isCurrent(n)) return 'exg-cell cur';
    if (this.isAnswered(n)) return 'exg-cell ans';
    return 'exg-cell';
  }

  finish(): void {
    if (this.finishing()) return;
    this.finishing.set(true);
    clearInterval(this.timerRef);

    this.service.finishAttempt(this.attemptId).subscribe({
      next: res => {
        // Simulado finalizado → a sessão volta às regras normais (a tela de resultado
        // segue montada, então encerramos o modo-prova aqui explicitamente).
        this.session.endExam();
        this.resultScore.set({
          strategy: res.score.strategy,
          percentage: res.score.percentage,
          correct: res.score.correctAnswers,
          total: res.score.totalQuestions,
          estimatedScoreMin: res.score.estimatedScoreMin ?? null,
          estimatedScoreMax: res.score.estimatedScoreMax ?? null,
          coherence: res.score.coherence ?? null,
          difficultyBreakdown: res.score.difficultyBreakdown ?? null,
          subjectPerformance: res.subjectPerformance ?? [],
          avgTimePerQuestionSeconds: res.avgTimePerQuestionSeconds ?? 0,
          totalTimeSeconds: res.totalTimeSeconds ?? 0,
          xpEarned: res.xpEarned ?? 0,
        });
        this.triResult.set(res.triResult ?? null);
        this.userService.loadProfile().subscribe();
        // Vinheta ao terminar (Free) — o cronômetro já parou; o resultado aparece ao fechar.
        this.vignette.show('simuladoFinish').then(() => {
          if (this.isFreePlan) this.analytics.paywall('score_locked');
          this.showResult.set(true);
          this.finishing.set(false);
          this.celebration.enqueue(res.unlockedAchievements);
        });
      },
      error: () => this.finishing.set(false),
    });
  }

  pause(): void {
    if (this.pausing()) return;
    this.pausing.set(true);
    clearInterval(this.timerRef);
    this.trackExit('pause');

    this.service.pauseAttempt(this.attemptId).subscribe({
      next: () => {
        this.allowLeave = true;
        this.router.navigate(['/simulados']);
      },
      error: () => {
        this.pausing.set(false);
        this.allowLeave = true;
        this.router.navigate(['/simulados']);
      },
    });
  }

  // ── Aviso ao sair no meio da prova (clicar em outra aba do menu / voltar) ──────

  /** Saída liberada (pausou, finalizou ou o servidor encerrou a tentativa). */
  private allowLeave = false;
  leaveOpen = signal(false);
  leaveBusy = signal<'pause' | null>(null);
  private leaveDecision?: Subject<boolean>;

  /**
   * Chamado pelo `leaveExamGuard` antes de sair da rota. Com a prova em andamento,
   * segura a navegação e abre o aviso; a decisão do aluno libera (true) ou cancela (false).
   */
  canLeave(): boolean | Observable<boolean> {
    if (this.allowLeave || this.showResult() || this.timeExpired() || this.finishing() || this.pausing()) {
      return true;
    }
    // Uma navegação anterior ainda pendente é cancelada — vale a mais recente.
    this.resolveLeave(false);
    this.leaveDecision = new Subject<boolean>();
    this.leaveOpen.set(true);
    return this.leaveDecision.pipe(take(1));
  }

  private resolveLeave(allow: boolean): void {
    const d = this.leaveDecision;
    this.leaveDecision = undefined;
    d?.next(allow);
    d?.complete();
  }

  /** "Continuar no simulado": fecha o aviso e cancela a navegação. */
  stayInExam(): void {
    if (this.leaveBusy()) return;
    this.leaveOpen.set(false);
    this.resolveLeave(false);
  }

  /** "Pausar e sair": congela o tempo no servidor e segue para a aba escolhida. */
  pauseAndLeave(): void {
    if (this.leaveBusy()) return;
    this.leaveBusy.set('pause');
    clearInterval(this.timerRef);
    this.trackExit('leave');
    const done = (ok: boolean) => {
      if (!ok) this.notify.warning('Não foi possível pausar no servidor. O tempo pode continuar correndo.');
      this.allowLeave = true;
      this.leaveBusy.set(null);
      this.leaveOpen.set(false);
      this.resolveLeave(true);
    };
    this.service.pauseAttempt(this.attemptId).subscribe({ next: () => done(true), error: () => done(false) });
  }

  /** "Finalizar": cancela a navegação e encerra a prova, mostrando o resultado. */
  finishFromLeave(): void {
    if (this.leaveBusy()) return;
    this.leaveOpen.set(false);
    this.resolveLeave(false);
    this.finish();
  }

  get formattedAvgTime(): string {
    return this.formatDuration(this.resultScore()?.avgTimePerQuestionSeconds ?? 0);
  }

  /** Tempo total na prova (relógio do servidor). */
  get formattedTotalTime(): string {
    return this.formatDuration(this.resultScore()?.totalTimeSeconds ?? 0);
  }

  /**
   * Formata uma duração conforme a preferência do aluno (Perfil › Configurações › Aparência):
   * "MINUTES" nunca mostra hora (os minutos acumulam, ex: 95min); "HOURS_MINUTES" mostra h quando
   * aplicável (ex: 1h 35min).
   */
  private formatDuration(s: number): string {
    if (s <= 0) return '—';
    if (s < 60) return `${s}s`;
    const sec = s % 60;
    if (this.theme.timeFormat() === 'MINUTES') {
      const m = Math.floor(s / 60);
      return sec > 0 ? `${m}min ${sec}s` : `${m}min`;
    }
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    if (h > 0) return m > 0 ? `${h}h ${m}min` : `${h}h`;
    return sec > 0 ? `${m}min ${sec}s` : `${m}min`;
  }

  goToSimulados(): void {
    this.router.navigate(['/simulados']);
  }

  /** CTA de conversão: nota ofuscada no plano Free (ver res-blur no template). */
  goToPlanos(): void {
    this.router.navigate(['/planos'], { queryParams: { from: 'score_locked' } });
  }

  /** Medição: saiu sem finalizar (pausou pelo botão, ou pausou ao tentar ir para outra tela). */
  private trackExit(reason: 'pause' | 'leave'): void {
    this.analytics.track('simulado_exit', {
      reason, answered: this.answeredCount, total: this.totalQuestions(), question: this.currentNumber(),
    });
  }

  /** Abre a revisão do gabarito da tentativa recém-finalizada (Handoff §5.3). */
  goToReview(): void {
    this.router.navigate(['/simulados/revisao', this.attemptId], {
      state: {
        totalQuestions: this.totalQuestions(),
        examTitle: this.examTitle(),
      },
    });
  }

  // ── Apresentação do resultado (puramente visual) ──────────────────────────

  /** Troféu por faixa: ≥70 ouro, 40–69 prata, <40 bronze (mesma régua da lista). */
  get resultTrophy(): string {
    const pct = this.resultScore()?.percentage ?? 0;
    if (pct >= 70) return 'assets/lottie/trophy.json';
    if (pct >= 40) return 'assets/lottie/trophy-silver.json';
    return 'assets/lottie/trophy-bronze.json';
  }

  /** Circunferência do anel de % (r=52 no viewBox 120x120). */
  readonly ringCircumference = 2 * Math.PI * 52;

  /** Offset do traço do anel proporcional ao percentual de acerto. */
  get ringOffset(): number {
    const pct = this.resultScore()?.percentage ?? 0;
    return this.ringCircumference * (1 - Math.min(100, Math.max(0, pct)) / 100);
  }

  /** Rótulo da procedência dos parâmetros TRI da área. */
  sourceLabel(source: string): string {
    const map: Record<string, string> = {
      CALIBRATED: 'calibrado (INEP)',
      SYNTHETIC: 'estimativa (não calibrado)',
      MIXED: 'misto',
    };
    return map[source] ?? source;
  }

  /** True quando alguma área usa parâmetros sintéticos (estimativa não calibrada). */
  get triHasSynthetic(): boolean {
    return (this.triResult()?.areas ?? []).some(a => a.source !== 'CALIBRATED');
  }

  /** True quando as áreas são calibradas mas nenhuma foi equalizada (métrica interna). */
  get triHasUnequalized(): boolean {
    const areas = this.triResult()?.areas ?? [];
    return areas.length > 0 && !areas.some(a => a.source !== 'CALIBRATED') && areas.some(a => !a.equalized);
  }

  /** Rótulo legível da área do ENEM (código vindo dos microdados). */
  areaLabel(code: string): string {
    const map: Record<string, string> = {
      CN: 'Ciências da Natureza',
      CH: 'Ciências Humanas',
      LC: 'Linguagens e Códigos',
      MT: 'Matemática',
      GERAL: 'Geral',
    };
    return map[code] ?? code;
  }

  get coherenceLabel(): string {
    const map: Record<string, string> = { HIGH: 'Alta', MEDIUM: 'Média', LOW: 'Baixa' };
    return map[this.resultScore()?.coherence ?? ''] ?? '—';
  }

  get coherenceClass(): string {
    const map: Record<string, string> = { HIGH: 'coher-high', MEDIUM: 'coher-mid', LOW: 'coher-low' };
    return map[this.resultScore()?.coherence ?? ''] ?? '';
  }

  get questionNumbers(): number[] {
    const total = this.totalQuestions();
    return total > 0 ? Array.from({ length: total }, (_, i) => i + 1) : [];
  }

  // ── Denúncia de questão ────────────────────────────────────────────────────

  /** Motivos oferecidos ao aluno (code = enviado ao backend; label = exibido). */
  readonly reportReasons: { code: string; label: string }[] = [
    { code: 'GABARITO', label: 'Gabarito incorreto' },
    { code: 'ENUNCIADO', label: 'Enunciado incompleto' },
    { code: 'IMAGEM', label: 'Imagem não carrega' },
    { code: 'ALTERNATIVAS', label: 'Alternativas erradas' },
    { code: 'OUTRO', label: 'Outro' },
  ];

  reportOpen = signal(false);
  reportReason = signal('');
  reportComment = signal('');
  reportSending = signal(false);

  openReport(): void {
    if (!this.currentQuestion()) return;
    this.reportReason.set('');
    this.reportComment.set('');
    this.reportOpen.set(true);
  }

  closeReport(): void {
    if (this.reportSending()) return;
    this.reportOpen.set(false);
  }

  setReportReason(code: string): void {
    this.reportReason.set(code);
  }

  onReportComment(event: Event): void {
    this.reportComment.set((event.target as HTMLTextAreaElement).value);
  }

  submitReport(): void {
    const q = this.currentQuestion();
    const reason = this.reportReason();
    if (!q || !reason || this.reportSending()) return;

    this.reportSending.set(true);
    this.service.reportQuestion(q.questionId, reason, this.reportComment().trim() || undefined).subscribe({
      next: () => {
        this.reportSending.set(false);
        this.reportOpen.set(false);
        this.notify.success('Obrigado! A questão foi reportada para revisão.');
      },
      error: () => {
        this.reportSending.set(false);
        this.notify.error('Não foi possível enviar a denúncia. Tente novamente.');
      },
    });
  }
}
