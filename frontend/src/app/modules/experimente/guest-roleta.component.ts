import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { FormatTextPipe } from '../../shared/pipes/format-text.pipe';
import { RoletaQuestion } from '../roleta/roleta.model';
import { GuestRoletaService } from './guest-roleta.service';
import { MascotLoaderComponent } from '../../shared/components/mascot-loader/mascot-loader.component';

type Screen = 'loading' | 'error' | 'play' | 'wall';

interface GuestProgress {
  answered: number;
  correct: number;
  ids: string[];
}

/**
 * Roleta guest — amostra para visitantes não autenticados. Abre já dentro de uma "trilha"
 * (mix aleatório de questões), joga até GUEST_LIMIT questões e mostra o muro de cadastro.
 *
 * O progresso é persistido no navegador (localStorage) — atualizar a página ou ir ao login e
 * voltar NÃO reinicia o teaser nem permite refazer. Esgotado o limite, cai direto no muro.
 */
@Component({
  selector: 'app-guest-roleta',
  standalone: true,
  imports: [CommonModule, RouterLink, FormatTextPipe, MascotLoaderComponent],
  templateUrl: './guest-roleta.component.html',
  styleUrl: './guest-roleta.component.scss',
})
export class GuestRoletaComponent implements OnInit {
  private svc = inject(GuestRoletaService);
  private auth = inject(AuthService);
  private router = inject(Router);

  /** Quantidade de questões liberadas ao visitante antes do muro de cadastro. */
  readonly GUEST_LIMIT = 10;
  private readonly STORAGE_KEY = 'answer_guest_roleta';

  protected readonly screen = signal<Screen>('loading');
  /** Fila de questões carregadas nesta sessão (já sem as que o visitante respondeu antes). */
  protected readonly queue = signal<RoletaQuestion[]>([]);

  /** Totais persistidos (sobrevivem a refresh / navegação). */
  protected readonly answeredTotal = signal(0);
  protected readonly correctCount = signal(0);
  private answeredIds: string[] = [];

  protected readonly selectedOptionId = signal<string | null>(null);
  protected readonly answered = signal(false);
  protected readonly lastCorrect = signal(false);
  protected readonly correctOptionId = signal<string | null>(null);
  protected readonly submitting = signal(false);

  protected readonly current = computed<RoletaQuestion | null>(() => this.queue()[0] ?? null);
  /** Número exibido no HUD, estável antes e depois de responder a questão atual. */
  protected readonly displayNumber = computed(() =>
    Math.min(this.GUEST_LIMIT, this.answered() ? this.answeredTotal() : this.answeredTotal() + 1));

  ngOnInit(): void {
    // Usuário logado não precisa da amostra — vai direto para a roleta real.
    if (this.auth.isAuthenticated()) {
      this.router.navigate(['/trilha']);
      return;
    }

    const p = this.loadProgress();
    this.answeredTotal.set(p.answered);
    this.correctCount.set(p.correct);
    this.answeredIds = p.ids;

    // Já esgotou o teaser → muro de cadastro direto (não reabre questões).
    if (p.answered >= this.GUEST_LIMIT) {
      this.screen.set('wall');
      return;
    }
    this.load();
  }

  private load(): void {
    this.screen.set('loading');
    const remaining = this.GUEST_LIMIT - this.answeredTotal();
    // Busca um lote maior e remove as já respondidas antes; pega só o que falta para 10.
    this.svc.getQuestions(this.GUEST_LIMIT * 2).subscribe({
      next: res => {
        const already = new Set(this.answeredIds);
        const available = (res.questions ?? []).filter(q => !already.has(q.id));
        const batch = available.slice(0, remaining);
        if (batch.length === 0) {
          // Sem questões novas para servir → encerra no muro.
          this.screen.set('wall');
          return;
        }
        this.queue.set(batch);
        this.resetQuestion();
        this.screen.set('play');
      },
      error: () => this.screen.set('error'),
    });
  }

  protected select(optionId: string): void {
    if (this.answered() || this.submitting()) return;
    this.selectedOptionId.set(optionId);
  }

  protected confirm(): void {
    const q = this.current();
    const opt = this.selectedOptionId();
    if (!q || !opt || this.answered() || this.submitting()) return;

    this.submitting.set(true);
    this.svc.answer(q.id, opt).subscribe({
      next: res => {
        this.answered.set(true);
        this.lastCorrect.set(res.correct);
        this.correctOptionId.set(res.correctOptionId);

        // Contabiliza e persiste na hora — refresh após responder não permite refazer.
        this.answeredTotal.update(n => n + 1);
        if (res.correct) this.correctCount.update(c => c + 1);
        this.answeredIds.push(q.id);
        this.saveProgress();

        this.submitting.set(false);
      },
      error: () => this.submitting.set(false),
    });
  }

  protected next(): void {
    if (!this.answered()) return;
    if (this.answeredTotal() >= this.GUEST_LIMIT) {
      this.screen.set('wall');
      return;
    }
    const rest = this.queue().slice(1);
    if (rest.length === 0) {
      // Acabaram as questões desta sessão antes de chegar a 10.
      this.screen.set('wall');
      return;
    }
    this.queue.set(rest);
    this.resetQuestion();
  }

  private resetQuestion(): void {
    this.selectedOptionId.set(null);
    this.answered.set(false);
    this.lastCorrect.set(false);
    this.correctOptionId.set(null);
  }

  protected optionState(optionId: string): 'idle' | 'selected' | 'correct' | 'wrong' {
    if (!this.answered()) {
      return this.selectedOptionId() === optionId ? 'selected' : 'idle';
    }
    if (optionId === this.correctOptionId()) return 'correct';
    if (optionId === this.selectedOptionId()) return 'wrong';
    return 'idle';
  }

  protected diffLabel(d: string): string {
    switch ((d || '').toUpperCase()) {
      case 'EASY': return 'Fácil';
      case 'HARD': return 'Difícil';
      default: return 'Médio';
    }
  }

  private loadProgress(): GuestProgress {
    try {
      const raw = localStorage.getItem(this.STORAGE_KEY);
      if (raw) {
        const p = JSON.parse(raw);
        return {
          answered: Number(p.answered) || 0,
          correct: Number(p.correct) || 0,
          ids: Array.isArray(p.ids) ? p.ids : [],
        };
      }
    } catch { /* storage indisponível — começa do zero */ }
    return { answered: 0, correct: 0, ids: [] };
  }

  private saveProgress(): void {
    try {
      localStorage.setItem(this.STORAGE_KEY, JSON.stringify({
        answered: this.answeredTotal(),
        correct: this.correctCount(),
        ids: this.answeredIds,
      }));
    } catch { /* ignora falha de storage */ }
  }
}
