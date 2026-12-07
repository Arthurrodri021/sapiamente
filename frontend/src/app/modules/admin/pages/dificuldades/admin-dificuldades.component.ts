import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe, NgTemplateOutlet } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AdminInsightsService } from '../../admin-insights.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { DifficultyInsights, InsightsSource, QuestionInsight } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/**
 * Inteligência · Onde os alunos erram: acerto por disciplina e por questão (simulado + Trilha),
 * alternativa errada que mais engana, chute rápido e dificuldade cadastrada desalinhada.
 */
@Component({
  selector: 'app-admin-dificuldades',
  standalone: true,
  imports: [DecimalPipe, NgTemplateOutlet, FormsModule, RouterLink, AdminSpinnerComponent],
  templateUrl: './admin-dificuldades.component.html',
})
export class AdminDificuldadesComponent implements OnInit {
  private api = inject(AdminInsightsService);
  private notify = inject(NotificationService);

  protected readonly periods = [
    { days: 7, label: '7 dias' }, { days: 30, label: '30 dias' },
    { days: 90, label: '90 dias' }, { days: 0, label: 'Tudo' },
  ];
  protected readonly sources: { id: InsightsSource; label: string }[] = [
    { id: 'ALL', label: 'Simulado + Trilha' }, { id: 'SIMULADO', label: 'Simulado' }, { id: 'TRILHA', label: 'Trilha' },
  ];
  protected readonly minOptions = [1, 5, 10, 20, 50];
  /** Abaixo disso a disciplina aparece como amostra pequena (conclusão frágil). */
  protected readonly smallSample = 20;

  protected days = signal(30);
  protected source = signal<InsightsSource>('ALL');
  protected examType = signal('');
  protected minAnswers = signal(10);

  protected data = signal<DifficultyInsights | null>(null);
  protected loading = signal(true);
  protected expanded = signal<string | null>(null);

  ngOnInit(): void {
    this.load();
  }

  protected setDays(d: number): void { if (this.days() !== d) { this.days.set(d); this.load(); } }
  protected setSource(s: InsightsSource): void { if (this.source() !== s) { this.source.set(s); this.load(); } }
  protected setExamType(t: string): void { this.examType.set(t); this.load(); }
  protected setMin(n: number): void { this.minAnswers.set(Number(n)); this.load(); }

  protected load(): void {
    this.loading.set(true);
    this.expanded.set(null);
    this.api.difficulties(this.days(), this.source(), this.examType(), this.minAnswers()).subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: () => { this.notify.error('Não foi possível carregar a análise de erros.'); this.loading.set(false); },
    });
  }

  protected toggle(q: QuestionInsight, list: string): void {
    const key = list + q.questionId;
    this.expanded.set(this.expanded() === key ? null : key);
  }

  /** Cor da barra de acerto: vermelho < 40%, amarelo < 60%, teal acima. */
  protected barClass(pct?: number): string {
    if (pct == null) return '';
    return pct < 40 ? 'err' : pct < 60 ? 'warn' : '';
  }

  protected pct(v?: number): string {
    return v == null ? '—' : `${String(v).replace('.', ',')}%`;
  }

  protected seconds(v?: number): string {
    return v == null ? '—' : `${Math.round(v)} s`;
  }

  protected difficultyLabel(d?: string): string {
    return d === 'EASY' ? 'Fácil' : d === 'HARD' ? 'Difícil' : d === 'MEDIUM' ? 'Média' : '—';
  }

  protected areaLabel(a?: string): string {
    return a === 'LINGUAGENS' ? 'Linguagens' : a === 'HUMANAS' ? 'Humanas' : a === 'EXATAS' ? 'Exatas/Natureza' : '';
  }
}
