import { Component, OnDestroy, OnInit, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { UserService } from '../../core/services/user.service';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { FormatTextPipe } from '../../shared/pipes/format-text.pipe';
import { DailyChallengeService } from '../../core/services/daily-challenge.service';
import { DailyChallenge, DcReviewItem, DcReviewOption } from '../../core/models/daily-challenge.model';
import { SurvivalService } from '../../core/services/survival.service';
import { SurvivalAnswer, SurvivalQuestion } from '../../core/models/survival.model';
import { MarathonService } from '../../core/services/marathon.service';
import { MarathonQuestion, MarathonSummary } from '../../core/models/marathon.model';
import { ChallengeService } from '../../core/services/challenge.service';
import { StudentChallenge } from '../../core/models/challenge.model';
import { NotificationService } from '../../core/services/notification.service';
import { AuthService } from '../../core/services/auth.service';
import { VignetteService } from '../../core/services/vignette.service';


/**
 * Desafios — hub de gamificação. Traz a Dinâmica 1 (Desafio do Dia) e o RANKING embutido (com
 * seletor de dinâmica), acessível sem participar. As demais dinâmicas entram nesse mesmo ranking.
 */
@Component({
  selector: 'app-desafios',
  standalone: true,
  imports: [CommonModule, RouterLink, LottieIconComponent, AnimatedEmojiComponent, FormatTextPipe],
  templateUrl: './desafios.component.html',
  styleUrl: './desafios.component.scss',
})
export class DesafiosComponent implements OnInit, OnDestroy {
  private userService = inject(UserService);
  private dcService = inject(DailyChallengeService);
  private svService = inject(SurvivalService);
  private maService = inject(MarathonService);
  private challengeService = inject(ChallengeService);
  private notify = inject(NotificationService);
  private auth = inject(AuthService);
  private vignette = inject(VignetteService);

  /** Login tardio: visitante vê o hub e o ranking; jogar as dinâmicas exige conta. */
  protected get isLoggedIn(): boolean {
    return this.auth.isAuthenticated();
  }

  // Relógio para os contadores de reset (dia/semana/mês).
  protected readonly now = signal(Date.now());
  private timer?: ReturnType<typeof setInterval>;

  streakDays = computed(() => this.userService.currentProfile()?.streakDays ?? 0);
  firstName = computed(() => {
    const name = this.userService.currentProfile()?.name ?? 'Estudante';
    return name.split(/\s+/)[0] || 'Estudante';
  });

  // ── Metas (desafios configurados pelo admin) ──
  protected readonly metas = signal<StudentChallenge[]>([]);
  protected readonly metasOpen = signal(false);
  protected readonly scopeLabel: Record<string, string> = { DAILY: 'Diária', WEEKLY: 'Semanal' };
  protected readonly goalVerb: Record<string, string> = {
    ANSWER_QUESTIONS: 'Responder questões',
    FINISH_SIMULADO: 'Finalizar simulados',
    CORRECT_STREAK: 'Sequência de acertos',
    KEEP_STREAK: 'Manter a ofensiva (dias)',
  };
  /**
   * Uma linha só com o que a meta pede: a descrição do admin (ex.: "Responda 10 questões hoje") ou,
   * sem ela, o objetivo + alvo ("Responder questões · 10"). Antes eram 2 linhas que se repetiam.
   */
  protected metaLine(m: StudentChallenge): string {
    if (m.description?.trim()) return m.description.trim();
    return `${this.goalVerb[m.goalType] ?? m.goalType} · ${m.goalTarget}`;
  }

  protected metaPercent(m: StudentChallenge): number {
    return m.goalTarget > 0 ? Math.min(100, Math.round((m.progress / m.goalTarget) * 100)) : 0;
  }

  // ── Desafio do Dia ──
  protected readonly dc = signal<DailyChallenge | null>(null);
  protected readonly view = signal<'home' | 'play' | 'survival' | 'marathon' | 'dc-review'>('home');
  protected readonly selections = signal<Record<string, string>>({});
  protected readonly submitting = signal(false);
  // Revisão do desafio do dia (modal de opção pós-conclusão + tela de revisão).
  protected readonly dcResultModal = signal(false);
  protected readonly dcReview = signal<DcReviewItem[] | null>(null);
  protected readonly dcStarting = signal(false);
  protected readonly dcReviewLoading = signal(false);

  // ── Morte Súbita (Dinâmica 3) ──
  protected readonly svRunId = signal<string | null>(null);
  protected readonly svQuestion = signal<SurvivalQuestion | null>(null);
  protected readonly svStreak = signal(0);
  protected readonly svPicked = signal<string | null>(null);   // alternativa clicada
  protected readonly svCorrectId = signal<string | null>(null); // revelada após responder
  protected readonly svBusy = signal(false);
  protected readonly svResult = signal<SurvivalAnswer | null>(null); // tela de fim
  protected readonly svStarting = signal(false);

  // ── Maratona (Dinâmica 2) ──
  protected readonly maSessionId = signal<string | null>(null);
  protected readonly maQuestion = signal<MarathonQuestion | null>(null);
  protected readonly maPoints = signal(0);
  protected readonly maCombo = signal(0);
  protected readonly maMultiplier = signal(1);
  protected readonly maGain = signal<number | null>(null);      // +pontos do último acerto (flutuante)
  protected readonly maPicked = signal<string | null>(null);
  protected readonly maCorrectId = signal<string | null>(null);
  protected readonly maBusy = signal(false);
  protected readonly maStarting = signal(false);
  protected readonly maEnding = signal(false);
  protected readonly maSummary = signal<MarathonSummary | null>(null); // tela de resumo

  protected readonly answeredCount = computed(() => Object.keys(this.selections()).length);
  protected readonly allAnswered = computed(() => {
    const c = this.dc();
    if (!c || c.status !== 'IN_PROGRESS') return false;
    const sel = this.selections();
    return c.questions.length > 0 && c.questions.every(q => !!sel[q.id]);
  });

  // Renderiza fórmulas |math| (MathJax) quando as questões entram em tela (desafio ou morte súbita).
  private readonly mathTypeset = effect(() => {
    const daily = this.view() === 'play' && (this.dc()?.questions?.length ?? 0) > 0;
    const survival = this.view() === 'survival' && !!this.svQuestion();
    const marathon = this.view() === 'marathon' && !!this.maQuestion();
    const review = this.view() === 'dc-review' && (this.dcReview()?.length ?? 0) > 0;
    if (daily || survival || marathon || review) {
      setTimeout(
        () => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(),
        0,
      );
    }
  });

  ngOnInit(): void {
    // Login tardio: desafio do dia e metas exigem conta — o visitante vê o hub + o ranking público.
    if (this.isLoggedIn) {
      this.dcService.getToday().subscribe({ next: c => this.dc.set(c), error: () => { /* silencioso */ } });
      this.loadMetas();
    }
    this.timer = setInterval(() => this.now.set(Date.now()), 1000);
  }

  private loadMetas(): void {
    this.challengeService.list().subscribe({
      next: list => this.metas.set(list),
      error: () => { /* metas são opcionais; silencioso */ },
    });
  }

  /** Abre a modal de metas, recarregando o progresso mais recente. */
  protected openMetas(): void {
    this.loadMetas();
    this.metasOpen.set(true);
  }

  protected closeMetas(): void {
    this.metasOpen.set(false);
  }

  ngOnDestroy(): void {
    if (this.timer) clearInterval(this.timer);
  }

  /** Tempo até o próximo reset (dia/semana/mês), formatado, atualizado a cada segundo. */
  protected countdownFor(period: 'DAILY' | 'WEEKLY' | 'MONTHLY'): string {
    const diff = Math.max(0, this.nextReset(period) - this.now());
    const total = Math.floor(diff / 1000);
    const d = Math.floor(total / 86400);
    const h = Math.floor((total % 86400) / 3600);
    const m = Math.floor((total % 3600) / 60);
    const s = total % 60;
    if (d > 0) return `${d}d ${h}h`;
    if (h > 0) return `${h}h ${m}m`;
    return `${m}m ${s}s`;
  }

  /** Fronteira do próximo reset: próxima meia-noite (dia), próxima segunda 00h (semana ISO) ou 1º do mês. */
  private nextReset(period: 'DAILY' | 'WEEKLY' | 'MONTHLY'): number {
    const d = new Date();
    if (period === 'DAILY') {
      return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1).getTime();
    }
    if (period === 'MONTHLY') {
      return new Date(d.getFullYear(), d.getMonth() + 1, 1).getTime();
    }
    const daysUntilMonday = ((8 - d.getDay()) % 7) || 7; // semana ISO reinicia na segunda
    return new Date(d.getFullYear(), d.getMonth(), d.getDate() + daysUntilMonday).getTime();
  }

  protected startPlay(): void {
    if (!this.auth.requireLogin('/desafios')) return;
    if (this.dcStarting()) return;
    this.dcStarting.set(true);
    // Vinheta antes de começar (Free) — e só depois liga o relógio no servidor (start), para o
    // tempo do anúncio não entrar no desempate do ranking.
    this.vignette.show('challengeStart').then(ok => {
      if (!ok) { this.dcStarting.set(false); return; }
      this.dcService.start().subscribe({
        next: c => {
          this.dc.set(c);
          this.dcStarting.set(false);
          if (c.status !== 'IN_PROGRESS') return; // já concluído / sem questões: o card mostra
          this.selections.set({});
          this.view.set('play');
        },
        error: () => {
          this.dcStarting.set(false);
          this.notify.error('Não foi possível iniciar o desafio.');
        },
      });
    });
  }

  protected pick(qId: string, optId: string): void {
    this.selections.update(s => ({ ...s, [qId]: optId }));
  }

  protected isPicked(qId: string, optId: string): boolean {
    return this.selections()[qId] === optId;
  }

  protected submit(): void {
    if (this.submitting() || !this.allAnswered()) return;
    this.submitting.set(true);
    const answers = Object.entries(this.selections())
      .map(([questionId, selectedOptionId]) => ({ questionId, selectedOptionId }));
    this.dcService.submit(answers).subscribe({
      next: c => {
        this.dc.set(c);
        this.view.set('home');
        this.submitting.set(false);
        this.dcResultModal.set(true); // modal de opção: verificar questões ou voltar
        this.loadMetas(); // metas em tempo real (responder o desafio move ANSWER_QUESTIONS)
        this.userService.loadProfile().subscribe({ error: () => { /* header atualiza depois */ } });
      },
      error: () => { this.submitting.set(false); },
    });
  }

  protected formatTime(ms: number): string {
    const s = Math.round(ms / 1000);
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m > 0 ? `${m}m ${r.toString().padStart(2, '0')}s` : `${r}s`;
  }

  // ── Revisão do Desafio do Dia ─────────────────────────────────────────────────

  protected closeDcResultModal(): void {
    this.dcResultModal.set(false);
  }

  /** "Verificar questões": busca a revisão (gabarito + explicações) e abre a tela de revisão. */
  protected openDcReview(): void {
    this.dcResultModal.set(false);
    this.dcReviewLoading.set(true);
    this.dcService.review().subscribe({
      next: r => {
        this.dcReview.set(r.questions);
        this.view.set('dc-review');
        this.dcReviewLoading.set(false);
      },
      error: () => {
        this.dcReviewLoading.set(false);
        this.notify.error('Não foi possível carregar a revisão.');
      },
    });
  }

  protected closeDcReview(): void {
    this.view.set('home');
    this.dcReview.set(null);
  }

  /** Classe da alternativa na revisão: correta (verde), marcada-errada (vermelho) ou neutra. */
  protected dcRevOptClass(opt: DcReviewOption): string {
    if (opt.correct) return 'dc-rev-opt ok';
    if (opt.selected) return 'dc-rev-opt no';
    return 'dc-rev-opt';
  }

  /** Comentários a exibir: o da alternativa correta (sempre) + o da errada marcada (se errou). */
  protected dcRevComments(q: DcReviewItem): { label: string; text: string; type: 'ok' | 'no' }[] {
    const out: { label: string; text: string; type: 'ok' | 'no' }[] = [];
    const correct = q.options.find(o => o.correct);
    if (correct?.comment) out.push({ label: correct.label, text: correct.comment, type: 'ok' });
    if (!q.correct) {
      const wrong = q.options.find(o => o.selected && !o.correct);
      if (wrong?.comment) out.push({ label: wrong.label, text: wrong.comment, type: 'no' });
    }
    return out;
  }

  // ── Morte Súbita ───────────────────────────────────────────────────────────

  /** Inicia (ou retoma) uma rodada e entra no modo de jogo. */
  protected startSurvival(): void {
    if (this.svStarting()) return;
    if (!this.auth.requireLogin('/desafios')) return;
    this.svStarting.set(true);
    this.vignette.show('challengeStart').then(ok => {
      if (!ok) { this.svStarting.set(false); return; }
      this.beginSurvival();
    });
  }

  private beginSurvival(): void {
    this.resetSurvival();
    this.svService.start().subscribe({
      next: s => {
        this.svRunId.set(s.runId);
        this.svQuestion.set(s.question);
        this.svStreak.set(s.streak);
        this.view.set('survival');
        this.svStarting.set(false);
      },
      error: (err) => {
        this.svStarting.set(false);
        if (err?.status === 402) {
          this.notify.error('Sem corações para a Morte Súbita. Aguarde a recarga ou assine o Premium.');
        }
      },
    });
  }

  /** Clique numa alternativa = resposta imediata (adrenalina). Bloqueia durante a transição. */
  protected answerSurvival(optionId: string): void {
    if (this.svBusy() || this.svResult() || !this.svRunId()) return;
    this.svBusy.set(true);
    this.svPicked.set(optionId);
    this.svService.answer(this.svRunId()!, optionId).subscribe({
      next: a => {
        this.svCorrectId.set(a.correctOptionId);
        this.svStreak.set(a.streak);
        if (a.gameOver) {
          // Morte súbita debita 1 coração real — atualiza o header (vitória não debita).
          if (!a.victory) this.userService.loadProfile().subscribe({ error: () => { /* header depois */ } });
          // Revela o gabarito, depois mostra a tela de fim (morte súbita ou vitória).
          setTimeout(() => this.svResult.set(a), 1100);
        } else {
          // Acertou: revela por um instante e avança para a próxima (mais difícil).
          setTimeout(() => {
            this.svQuestion.set(a.nextQuestion);
            this.svPicked.set(null);
            this.svCorrectId.set(null);
            this.svBusy.set(false);
          }, 950);
        }
      },
      error: () => { this.svBusy.set(false); this.svPicked.set(null); },
    });
  }

  protected isSvPicked(optId: string): boolean { return this.svPicked() === optId; }
  protected isSvCorrect(optId: string): boolean { return this.svCorrectId() === optId; }
  protected isSvWrongPick(optId: string): boolean {
    return this.svPicked() === optId && this.svCorrectId() !== null && this.svCorrectId() !== optId;
  }

  /** Sai da morte súbita e volta ao hub (o ranking fica na página Ranking). */
  protected exitSurvival(): void {
    this.view.set('home');
    this.resetSurvival();
    this.loadMetas(); // metas em tempo real
  }

  private resetSurvival(): void {
    this.svRunId.set(null);
    this.svQuestion.set(null);
    this.svStreak.set(0);
    this.svPicked.set(null);
    this.svCorrectId.set(null);
    this.svBusy.set(false);
    this.svResult.set(null);
  }

  // ── Maratona ───────────────────────────────────────────────────────────────

  /** Inicia (ou retoma) uma sessão de Maratona e entra no modo de jogo. */
  protected startMarathon(): void {
    if (this.maStarting()) return;
    if (!this.auth.requireLogin('/desafios')) return;
    this.maStarting.set(true);
    this.vignette.show('challengeStart').then(ok => {
      if (!ok) { this.maStarting.set(false); return; }
      this.beginMarathon();
    });
  }

  private beginMarathon(): void {
    this.resetMarathon();
    this.maService.start().subscribe({
      next: s => {
        this.maSessionId.set(s.sessionId);
        this.maQuestion.set(s.question);
        this.maPoints.set(s.sessionPoints);
        this.maCombo.set(s.combo);
        this.maMultiplier.set(s.multiplier);
        this.view.set('marathon');
        this.maStarting.set(false);
        // A entrada na Maratona custa coração — atualiza o header.
        this.userService.loadProfile().subscribe({ error: () => { /* header depois */ } });
      },
      error: (err) => {
        this.maStarting.set(false);
        if (err?.status === 402) {
          this.notify.error('Sem corações para a Maratona. Aguarde a recarga ou assine o Premium.');
        }
      },
    });
  }

  /** Clique numa alternativa = resposta imediata. Endless: erro zera o combo mas não encerra. */
  protected answerMarathon(optionId: string): void {
    if (this.maBusy() || this.maSummary() || !this.maSessionId()) return;
    this.maBusy.set(true);
    this.maPicked.set(optionId);
    this.maService.answer(this.maSessionId()!, optionId).subscribe({
      next: a => {
        this.maCorrectId.set(a.correctOptionId);
        this.maCombo.set(a.combo);
        this.maMultiplier.set(a.multiplier);
        this.maPoints.set(a.sessionPoints);
        this.maGain.set(a.correct ? a.pointsGained : null);
        // Revela por um instante e avança (endless). Erro mostra o gabarito um pouco mais.
        setTimeout(() => {
          this.maQuestion.set(a.nextQuestion);
          this.maPicked.set(null);
          this.maCorrectId.set(null);
          this.maGain.set(null);
          this.maBusy.set(false);
        }, a.correct ? 850 : 1100);
      },
      error: () => { this.maBusy.set(false); this.maPicked.set(null); },
    });
  }

  protected isMaPicked(optId: string): boolean { return this.maPicked() === optId; }
  protected isMaCorrect(optId: string): boolean { return this.maCorrectId() === optId; }
  protected isMaWrongPick(optId: string): boolean {
    return this.maPicked() === optId && this.maCorrectId() !== null && this.maCorrectId() !== optId;
  }

  /** Encerra a sessão e mostra o resumo (pontos + posição no ranking). */
  protected endMarathon(): void {
    if (this.maEnding()) return;
    this.maEnding.set(true);
    this.maService.end().subscribe({
      next: s => { this.maSummary.set(s); this.maEnding.set(false); },
      error: () => { this.maEnding.set(false); this.exitMarathon(); },
    });
  }

  /** Sai da Maratona e volta ao hub (o ranking fica na página Ranking). */
  protected exitMarathon(): void {
    this.view.set('home');
    this.resetMarathon();
    this.loadMetas(); // metas em tempo real
  }

  private resetMarathon(): void {
    this.maSessionId.set(null);
    this.maQuestion.set(null);
    this.maPoints.set(0);
    this.maCombo.set(0);
    this.maMultiplier.set(1);
    this.maGain.set(null);
    this.maPicked.set(null);
    this.maCorrectId.set(null);
    this.maBusy.set(false);
    this.maSummary.set(null);
  }
}
