import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, effect, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { FormatTextPipe } from '../../shared/pipes/format-text.pipe';
import { ReviewService } from '../../core/services/review.service';
import { ReviewAnswer, ReviewQuestion } from '../../core/models/review.model';

/**
 * "Revisar meus erros" — player de repetição espaçada. Carrega as questões vencidas (sem gabarito),
 * uma por vez; ao responder, revela correta + comentário e atualiza a caixa (SRS) no servidor.
 */
@Component({
  selector: 'app-review',
  standalone: true,
  imports: [CommonModule, RouterLink, FormatTextPipe],
  templateUrl: './review.component.html',
  styleUrl: './review.component.scss',
})
export class ReviewComponent implements OnInit {
  private service = inject(ReviewService);
  private router = inject(Router);

  /** X do topo: sai da revisão e volta ao Início (padrão das telas de jogo). */
  protected back(): void { this.router.navigate(['/dashboard']); }

  protected readonly loading = signal(true);
  protected readonly queue = signal<ReviewQuestion[]>([]);
  protected readonly idx = signal(0);
  protected readonly current = computed(() => this.queue()[this.idx()] ?? null);
  protected readonly selected = signal<string[]>([]);
  protected readonly result = signal<ReviewAnswer | null>(null);
  protected readonly submitting = signal(false);
  protected readonly batchDone = signal(false);

  protected readonly reviewed = signal(0);
  protected readonly correctCount = signal(0);
  protected readonly masteredCount = signal(0);

  private seen = new Set<string>();

  protected readonly diffLabel: Record<string, string> = { EASY: 'Fácil', MEDIUM: 'Média', HARD: 'Difícil' };

  // Re-tipografa fórmulas ao trocar de questão ou revelar o gabarito.
  private readonly typeset = effect(() => {
    const has = !!this.current() || !!this.result();
    if (has) {
      setTimeout(
        () => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(),
        0,
      );
    }
  });

  ngOnInit(): void { this.loadBatch(); }

  private loadBatch(): void {
    this.loading.set(true);
    this.service.getNext(20).subscribe({
      next: res => {
        const fresh = res.items.filter(q => !this.seen.has(q.questionId));
        this.queue.set(fresh);
        this.idx.set(0);
        this.selected.set([]);
        this.result.set(null);
        this.batchDone.set(fresh.length === 0);
        this.loading.set(false);
      },
      error: () => { this.loading.set(false); this.batchDone.set(true); },
    });
  }

  protected isMultiple(q: ReviewQuestion): boolean { return q.questionType === 'multiple'; }
  protected isSelected(id: string): boolean { return this.selected().includes(id); }

  protected pick(id: string): void {
    if (this.result()) return; // já respondida
    const q = this.current();
    if (!q) return;
    if (this.isMultiple(q)) {
      const s = this.selected();
      this.selected.set(s.includes(id) ? s.filter(x => x !== id) : [...s, id]);
    } else {
      this.selected.set([id]);
    }
  }

  protected canSubmit(): boolean {
    return !this.result() && this.selected().length > 0 && !this.submitting();
  }

  protected submit(): void {
    const q = this.current();
    if (!q || !this.canSubmit()) return;
    this.submitting.set(true);
    this.service.answer(q.questionId, this.selected()).subscribe({
      next: res => {
        this.result.set(res);
        this.seen.add(q.questionId);
        this.reviewed.update(n => n + 1);
        if (res.correct) this.correctCount.update(n => n + 1);
        if (res.mastered) this.masteredCount.update(n => n + 1);
        this.submitting.set(false);
      },
      error: () => { this.submitting.set(false); },
    });
  }

  protected next(): void {
    if (this.idx() + 1 < this.queue().length) {
      this.idx.update(i => i + 1);
      this.selected.set([]);
      this.result.set(null);
    } else {
      this.batchDone.set(true);
    }
  }

  protected more(): void { this.loadBatch(); }

  protected optClass(optId: string): string {
    const r = this.result();
    if (!r) return this.isSelected(optId) ? 'rv-opt sel' : 'rv-opt';
    const o = r.options.find(x => x.id === optId);
    if (o?.correct) return 'rv-opt ok';
    if (o?.selected) return 'rv-opt no';
    return 'rv-opt';
  }

  protected revealCorrect(id: string): boolean {
    return this.result()?.options.find(o => o.id === id)?.correct ?? false;
  }
  protected revealSelectedWrong(id: string): boolean {
    const o = this.result()?.options.find(x => x.id === id);
    return !!o && o.selected && !o.correct;
  }

  /** Comentários exibidos: o da correta (sempre) + o da errada marcada (se errou). */
  protected comments(): { label: string; text: string; type: 'ok' | 'no' }[] {
    const r = this.result();
    if (!r) return [];
    const out: { label: string; text: string; type: 'ok' | 'no' }[] = [];
    for (const o of r.options) {
      if (o.correct && o.comment) out.push({ label: o.label, text: o.comment, type: 'ok' });
    }
    if (!r.correct) {
      for (const o of r.options) {
        if (o.selected && !o.correct && o.comment) out.push({ label: o.label, text: o.comment, type: 'no' });
      }
    }
    return out;
  }
}
