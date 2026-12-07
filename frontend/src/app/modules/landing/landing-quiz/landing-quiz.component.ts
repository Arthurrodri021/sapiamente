import { ChangeDetectionStrategy, Component, ElementRef, ViewChild, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AnimatedEmojiComponent } from '../../../shared/components/animated-emoji/animated-emoji.component';

interface QuizQuestion {
  area: string;
  statement: string;
  options: string[];
  /** Índice da alternativa correta (0 = A). */
  answer: number;
}

const LETTERS = ['A', 'B', 'C', 'D', 'E'];
const POINTS_PER_HIT = 10;
const START_HEARTS = 5;

/** Questões fixas do minijogo — só no navegador, sem API e sem salvar nada. */
const QUESTIONS: QuizQuestion[] = [
  {
    area: 'Matemática',
    statement: 'Uma loja vende um produto por R$ 120,00 e dá 15% de desconto à vista. Quanto se paga à vista?',
    options: ['R$ 96,00', 'R$ 100,00', 'R$ 102,00', 'R$ 105,00', 'R$ 108,00'],
    answer: 2,
  },
  {
    area: 'Linguagens',
    statement: 'Na frase "Li Machado de Assis nas férias", qual figura de linguagem aparece?',
    options: ['Metáfora', 'Metonímia', 'Hipérbole', 'Ironia', 'Eufemismo'],
    answer: 1,
  },
  {
    area: 'Natureza',
    statement: 'Na fotossíntese, as plantas absorvem gás carbônico e liberam qual gás?',
    options: ['Nitrogênio', 'Hidrogênio', 'Oxigênio', 'Metano', 'Hélio'],
    answer: 2,
  },
];

/**
 * Minijogo do topo da página inicial: 3 questões com corações, ofensiva e pontos.
 * Roda só no navegador (estado local) — não chama a API nem persiste nada.
 */
@Component({
  selector: 'app-landing-quiz',
  standalone: true,
  imports: [RouterLink, AnimatedEmojiComponent],
  templateUrl: './landing-quiz.component.html',
  styleUrl: './landing-quiz.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LandingQuizComponent {
  @ViewChild('continueBtn') private continueBtn?: ElementRef<HTMLButtonElement>;
  @ViewChild('resultTitle') private resultTitle?: ElementRef<HTMLElement>;
  @ViewChild('statement') private statementEl?: ElementRef<HTMLElement>;

  protected readonly letters = LETTERS;
  protected readonly questions = QUESTIONS;
  protected readonly total = QUESTIONS.length;

  protected readonly index = signal(0);
  /** Alternativa escolhida na questão atual (null = ainda não respondeu). */
  protected readonly selected = signal<number | null>(null);
  protected readonly hearts = signal(START_HEARTS);
  protected readonly points = signal(0);
  protected readonly hits = signal(0);
  protected readonly finished = signal(false);
  /** Incrementa a cada erro: chave que remonta a animação do coração partido. */
  protected readonly wrongCount = signal(0);
  /** Incrementa a cada acerto para reiniciar a animação do "+10". */
  protected readonly popId = signal(0);

  protected readonly question = computed(() => QUESTIONS[this.index()]);
  protected readonly answered = computed(() => this.selected() !== null);
  protected readonly correct = computed(() => this.selected() === this.question().answer);
  protected readonly isLast = computed(() => this.index() === this.total - 1);
  /** Ofensiva acende só ao terminar a fase. */
  protected readonly streak = computed(() => (this.finished() ? 1 : 0));
  protected readonly segments = computed(() =>
    QUESTIONS.map((_, i) => this.finished() || i < this.index() || (i === this.index() && this.answered())),
  );
  protected readonly correctLabel = computed(() => {
    const q = this.question();
    return `${LETTERS[q.answer]}) ${q.options[q.answer]}`;
  });

  protected optionState(i: number): 'idle' | 'right' | 'wrong' | 'dim' {
    const sel = this.selected();
    if (sel === null) return 'idle';
    if (i === this.question().answer) return 'right';
    if (i === sel) return 'wrong';
    return 'dim';
  }

  protected choose(i: number): void {
    if (this.answered()) return;
    this.selected.set(i);
    if (i === this.question().answer) {
      this.points.update(p => p + POINTS_PER_HIT);
      this.hits.update(h => h + 1);
      this.popId.update(n => n + 1);
    } else {
      this.hearts.update(h => Math.max(0, h - 1));
      this.wrongCount.update(n => n + 1);
    }
    // As alternativas ficam desabilitadas: leva o foco ao botão Continuar.
    setTimeout(() => this.continueBtn?.nativeElement.focus());
  }

  protected next(): void {
    if (!this.answered()) return;
    if (this.isLast()) {
      this.finished.set(true);
      setTimeout(() => this.resultTitle?.nativeElement.focus());
      return;
    }
    this.index.update(i => i + 1);
    this.selected.set(null);
    setTimeout(() => this.statementEl?.nativeElement.focus());
  }

  protected restart(): void {
    this.index.set(0);
    this.selected.set(null);
    this.hearts.set(START_HEARTS);
    this.points.set(0);
    this.hits.set(0);
    this.popId.set(0);
    this.wrongCount.set(0);
    this.finished.set(false);
    setTimeout(() => this.statementEl?.nativeElement.focus());
  }
}
