import { Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { CommonModule } from '@angular/common';
import { SimuladosService } from '../simulados.service';
import { AttemptAnswerDetail, FinishAttemptResponse, QuestionResponse, TriResult } from '../simulados.model';
import { FormatTextPipe } from '../../../shared/pipes/format-text.pipe';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';
import { LottieIconComponent } from '../../../shared/components/lottie-icon/lottie-icon.component';

type FilterMode = 'todas' | 'erros' | 'acertos';

@Component({
  selector: 'app-simulado-revisao',
  standalone: true,
  imports: [CommonModule, FormatTextPipe, MascotLoaderComponent, LottieIconComponent],
  templateUrl: './simulado-revisao.component.html',
  styleUrl: './simulado-revisao.component.scss',
})
export class SimuladoRevisaoComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private service = inject(SimuladosService);

  attemptId!: string;
  examTitle = signal('Simulado');
  totalQuestions = signal(0);
  currentNumber = signal(1);
  currentQuestion = signal<QuestionResponse | null>(null);
  loading = signal(true);
  filter = signal<FilterMode>('todas');
  allAnswers = signal<AttemptAnswerDetail[]>([]);

  /** Resultado (nota exata) da tentativa finalizada — mesma nota mostrada ao concluir. */
  result = signal<FinishAttemptResponse | null>(null);

  ngOnInit(): void {
    this.attemptId = this.route.snapshot.paramMap.get('attemptId')!;
    const state = history.state;
    this.totalQuestions.set(state?.totalQuestions || 0);
    this.examTitle.set(state?.examTitle || 'Simulado');

    this.service.getAttemptAnswers(this.attemptId).subscribe({
      next: answers => {
        this.allAnswers.set(answers);
        if (this.totalQuestions() === 0 && answers.length > 0) {
          this.totalQuestions.set(Math.max(...answers.map(a => a.questionNumber)));
        }
        this.loadQuestion(1);
      },
      error: () => this.loadQuestion(1),
    });

    // Nota exata (score + TRI) recalculada read-only no servidor — para o card "Sua nota".
    this.service.getAttemptResult(this.attemptId).subscribe({
      next: r => this.result.set(r),
      error: () => this.result.set(null),
    });
  }

  // ── Nota (card na revisão) ──────────────────────────────────────────────────
  /** Nota TRI (quando a prova tem itens ENEM calibrados/estimados). */
  get triResult(): TriResult | null {
    return this.result()?.triResult ?? null;
  }

  /** Estratégia de correção (ex.: ENEM_APPROXIMATION, SIMPLE). */
  get scoreStrategy(): string | null {
    return this.result()?.score.strategy ?? null;
  }

  /** True quando a prova é ENEM (faixa estimada /1000 no card). */
  get isEnem(): boolean {
    return this.scoreStrategy === 'ENEM_APPROXIMATION';
  }

  /** Rótulo legível da área do ENEM (código dos microdados). */
  areaLabel(code: string): string {
    const map: Record<string, string> = {
      CN: 'Ciências da Natureza', CH: 'Ciências Humanas',
      LC: 'Linguagens e Códigos', MT: 'Matemática', GERAL: 'Geral',
    };
    return map[code] ?? code;
  }

  /** Rótulo da procedência dos parâmetros TRI da área. */
  sourceLabel(source: string): string {
    const map: Record<string, string> = {
      CALIBRATED: 'calibrado (INEP)', SYNTHETIC: 'estimativa', MIXED: 'misto',
    };
    return map[source] ?? source;
  }

  private get answerMap(): Record<number, AttemptAnswerDetail> {
    const map: Record<number, AttemptAnswerDetail> = {};
    this.allAnswers().forEach(a => { map[a.questionNumber] = a; });
    return map;
  }

  getStatus(n: number): 'correct' | 'wrong' | 'blank' {
    const a = this.answerMap[n];
    if (!a) return 'blank';
    return a.isCorrect ? 'correct' : 'wrong';
  }

  get summary(): { pct: number; correct: number; wrong: number } {
    const total = this.totalQuestions();
    let correct = 0, wrong = 0;
    for (let n = 1; n <= total; n++) {
      const s = this.getStatus(n);
      if (s === 'correct') correct++;
      else if (s === 'wrong') wrong++;
    }
    return { pct: total > 0 ? correct / total * 100 : 0, correct, wrong };
  }

  get navList(): number[] {
    const total = this.totalQuestions();
    const all = Array.from({ length: total }, (_, i) => i + 1);
    const f = this.filter();
    if (f === 'todas') return all;
    if (f === 'erros') return all.filter(n => this.getStatus(n) === 'wrong');
    return all.filter(n => this.getStatus(n) === 'correct');
  }

  get questionNumbers(): number[] {
    const total = this.totalQuestions();
    return total > 0 ? Array.from({ length: total }, (_, i) => i + 1) : [];
  }

  /** Alternativas marcadas pelo aluno (1 em única, N em múltipla; cai no id único em dados antigos). */
  private selectedIdsOf(a: AttemptAnswerDetail | undefined): string[] {
    if (!a) return [];
    return a.selectedOptionIds?.length ? a.selectedOptionIds : [a.selectedOptionId];
  }

  private labelsFor(ids: string[]): string {
    const q = this.currentQuestion();
    if (!q) return '?';
    const labels = ids.map(id => q.options.find(o => o.id === id)?.label).filter(Boolean);
    return labels.length ? labels.join(', ') : '?';
  }

  verdict(): { text: string; type: 'ok' | 'no' | 'blank' } | null {
    const q = this.currentQuestion();
    if (!q) return null;
    const a = this.answerMap[this.currentNumber()];

    const correctLabels = this.labelsFor(q.options.filter(o => o.isCorrect).map(o => o.id));

    if (!a) {
      return { text: `— Você não respondeu esta questão · Correta(s): ${correctLabels}`, type: 'blank' };
    }

    const userLabels = this.labelsFor(this.selectedIdsOf(a));

    if (a.isCorrect) {
      return { text: `✓ Você acertou esta questão · Resposta: ${userLabels}`, type: 'ok' };
    }
    return { text: `✕ Você errou — sua marcação foi ${userLabels} · Correta(s): ${correctLabels}`, type: 'no' };
  }

  /**
   * Comentários a exibir na revisão: o(s) da(s) alternativa(s) correta(s) sempre;
   * e, se o aluno errou, também o(s) da(s) alternativa(s) errada(s) que ele marcou.
   */
  reviewComments(): { label: string; type: 'ok' | 'no'; text: string }[] {
    const q = this.currentQuestion();
    if (!q) return [];
    const a = this.answerMap[this.currentNumber()];
    const out: { label: string; type: 'ok' | 'no'; text: string }[] = [];

    for (const o of q.options) {
      if (o.isCorrect && o.comment) {
        out.push({ label: o.label ?? '?', type: 'ok', text: o.comment });
      }
    }
    if (a && !a.isCorrect) {
      const selected = this.selectedIdsOf(a);
      for (const o of q.options) {
        if (!o.isCorrect && selected.includes(o.id) && o.comment) {
          out.push({ label: o.label ?? '?', type: 'no', text: o.comment });
        }
      }
    }
    return out;
  }

  optClass(optId: string): string {
    const q = this.currentQuestion();
    const isCorrectOpt = q?.options.find(o => o.id === optId)?.isCorrect ?? false;
    if (isCorrectOpt) return 'ropt ok';

    const a = this.answerMap[this.currentNumber()];
    if (a && this.selectedIdsOf(a).includes(optId) && !a.isCorrect) return 'ropt no';
    return 'ropt';
  }

  otag(optId: string): { text: string; type: 'ok' | 'no' } | null {
    const q = this.currentQuestion();
    const isCorrectOpt = q?.options.find(o => o.id === optId)?.isCorrect ?? false;
    const a = this.answerMap[this.currentNumber()];
    const isSelected = this.selectedIdsOf(a).includes(optId);

    if (isCorrectOpt && isSelected) return { text: 'Sua resposta ✓', type: 'ok' };
    if (isCorrectOpt && !isSelected) return { text: 'Correta', type: 'ok' };
    if (!isCorrectOpt && isSelected) return { text: 'Sua resposta ✕', type: 'no' };
    return null;
  }

  gcellClass(n: number): string {
    const status = this.getStatus(n);
    const parts = ['rvg-cell'];
    if (status === 'correct') parts.push('ok');
    else if (status === 'wrong') parts.push('no');
    if (n === this.currentNumber()) parts.push('cur');
    if (this.filter() !== 'todas' && !this.navList.includes(n)) parts.push('dim');
    return parts.join(' ');
  }

  hasPrev(): boolean {
    const list = this.navList;
    return list.indexOf(this.currentNumber()) > 0;
  }

  hasNext(): boolean {
    const list = this.navList;
    const idx = list.indexOf(this.currentNumber());
    return idx >= 0 && idx < list.length - 1;
  }

  loadQuestion(n: number): void {
    this.loading.set(true);
    this.currentNumber.set(n);
    this.service.getQuestion(this.attemptId, n).subscribe({
      next: q => {
        this.currentQuestion.set(q);
        this.loading.set(false);
        setTimeout(() => (window as any).MathJax?.typesetPromise?.(), 0);
      },
      error: () => this.loading.set(false),
    });
  }

  prev(): void {
    const list = this.navList;
    const idx = list.indexOf(this.currentNumber());
    if (idx > 0) this.loadQuestion(list[idx - 1]);
  }

  next(): void {
    const list = this.navList;
    const idx = list.indexOf(this.currentNumber());
    if (idx >= 0 && idx < list.length - 1) this.loadQuestion(list[idx + 1]);
  }

  goTo(n: number): void {
    const total = this.totalQuestions();
    if (n < 1 || (total > 0 && n > total)) return;
    this.loadQuestion(n);
    this.scrollPageToTop();
  }

  setFilter(f: FilterMode): void {
    this.filter.set(f);
    const list = this.navList;
    if (list.length > 0) { this.loadQuestion(list[0]); this.scrollPageToTop(); }
  }

  /**
   * Rola ao topo ao trocar de questão na revisão. Zera todos os candidatos a scroller: no web o
   * container real é o `<body>` (`styles.scss`: `overflow-x: hidden` + `height: 100%` faz o
   * `overflow-y` virar `auto`), então `window.scrollTo` sozinho (age no `<html>`) não rolava nada.
   */
  private scrollPageToTop(): void {
    try { window.scrollTo({ top: 0, left: 0, behavior: 'auto' }); } catch { window.scrollTo(0, 0); }
    const scroller = document.scrollingElement as HTMLElement | null;
    if (scroller) scroller.scrollTop = 0;
    document.documentElement.scrollTop = 0;
    document.body.scrollTop = 0;
  }

  goBack(): void {
    this.router.navigate(['/simulados']);
  }

  /** CTA de conversão: nota ofuscada no plano Free (ver `locked` no result()). */
  goToPlanos(): void {
    this.router.navigate(['/planos'], { queryParams: { from: 'score_locked_review' } });
  }
}
