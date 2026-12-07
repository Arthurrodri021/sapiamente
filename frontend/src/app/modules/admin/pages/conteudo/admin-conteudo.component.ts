import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { AdminReportsService } from '../../admin-reports.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ReportedQuestion, ReportedQuestionDetail, ResolvedReport } from '../../admin.models';
import { FormatTextPipe } from '../../../../shared/pipes/format-text.pipe';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

type Tab = 'pendentes' | 'historico';

/**
 * Questões reportadas (handoff §3.7): moderação com duas abas.
 * - Pendentes: fila OPEN com detalhe expansível (motivos + comentários dos alunos),
 *   pré-visualização (visão do aluno), correção (abre a revisão da prova) e ações Revisar/Remover.
 * - Histórico: denúncias já resolvidas (revisadas/removidas) com data e ação tomada.
 * Dados reais via AdminReportsService. O badge da sidebar reflete o total pendente.
 */
@Component({
  selector: 'app-admin-conteudo',
  standalone: true,
  imports: [CommonModule, FormatTextPipe, AdminSpinnerComponent],
  templateUrl: './admin-conteudo.component.html',
  styleUrl: './admin-conteudo.component.scss',
})
export class AdminConteudoComponent implements OnInit {
  private reports = inject(AdminReportsService);
  private notify = inject(NotificationService);
  private router = inject(Router);

  protected readonly tab = signal<Tab>('pendentes');

  // ── Pendentes ──────────────────────────────────────────────────────────────
  protected readonly reported = signal<ReportedQuestion[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal(false);
  /** IDs em processamento (desabilita os botões da linha). */
  protected readonly resolving = signal<Set<string>>(new Set());

  /** Questão expandida (detalhe aberto); null = nenhuma. */
  protected readonly expandedId = signal<string | null>(null);
  /** Denúncia aberta no painel de detalhe (mestre-detalhe) — derivada de expandedId. */
  protected readonly selected = computed(() =>
    this.reported().find(r => r.id === this.expandedId()) ?? null);
  /** Cache de detalhes já carregados (questionId → detalhe). */
  protected readonly details = signal<Record<string, ReportedQuestionDetail>>({});
  /** IDs com detalhe em carregamento. */
  protected readonly loadingDetail = signal<Set<string>>(new Set());

  /** Questão em pré-visualização (modal); null = fechado. */
  protected readonly preview = signal<ReportedQuestionDetail | null>(null);

  // ── Histórico ──────────────────────────────────────────────────────────────
  protected readonly history = signal<ResolvedReport[]>([]);
  protected readonly loadingHistory = signal(false);
  protected readonly errorHistory = signal(false);
  private historyLoaded = false;

  ngOnInit(): void {
    this.loadPending();
  }

  protected setTab(t: Tab): void {
    this.tab.set(t);
    if (t === 'historico' && !this.historyLoaded) this.loadHistory();
  }

  // ── Carregamento ─────────────────────────────────────────────────────────────
  protected loadPending(): void {
    this.loading.set(true);
    this.error.set(false);
    this.reports.list().subscribe({
      next: rows => { this.reported.set(rows); this.loading.set(false); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }

  protected loadHistory(): void {
    this.loadingHistory.set(true);
    this.errorHistory.set(false);
    this.reports.history().subscribe({
      next: rows => { this.history.set(rows); this.historyLoaded = true; this.loadingHistory.set(false); },
      error: () => { this.errorHistory.set(true); this.loadingHistory.set(false); },
    });
  }

  // ── Detalhe expansível ───────────────────────────────────────────────────────
  protected toggleDetail(report: ReportedQuestion): void {
    if (this.expandedId() === report.id) {
      this.expandedId.set(null);
      return;
    }
    this.expandedId.set(report.id);
    if (this.details()[report.id]) return; // já em cache
    this.loadingDetail.update(s => new Set(s).add(report.id));
    this.reports.detail(report.id).subscribe({
      next: d => {
        this.details.update(m => ({ ...m, [report.id]: d }));
        this.clearLoadingDetail(report.id);
      },
      error: () => {
        this.clearLoadingDetail(report.id);
        this.notify.error('Não foi possível carregar os detalhes da denúncia.');
      },
    });
  }

  protected detailFor(id: string): ReportedQuestionDetail | undefined {
    return this.details()[id];
  }

  protected isLoadingDetail(id: string): boolean {
    return this.loadingDetail().has(id);
  }

  private clearLoadingDetail(id: string): void {
    this.loadingDetail.update(s => { const n = new Set(s); n.delete(id); return n; });
  }

  // ── Pré-visualização ─────────────────────────────────────────────────────────
  protected openPreview(detail: ReportedQuestionDetail): void {
    this.preview.set(detail);
    // Re-renderiza fórmulas LaTeX no conteúdo do modal.
    setTimeout(() => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(), 0);
  }

  protected closePreview(): void {
    this.preview.set(null);
  }

  protected isMultiple(detail: ReportedQuestionDetail): boolean {
    return detail.questionType === 'multiple';
  }

  // ── Corrigir (abre a revisão da prova na questão) ────────────────────────────
  protected corrigir(detail: ReportedQuestionDetail): void {
    if (!detail.examId) {
      this.notify.error('Questão sem prova associada — não é possível abrir a edição.');
      return;
    }
    this.router.navigate(['/admin', 'provas', detail.examId, 'revisar'], {
      queryParams: { question: detail.id },
    });
  }

  // ── Resolver ─────────────────────────────────────────────────────────────────
  protected resolve(report: ReportedQuestion, acao: 'revisar' | 'remover'): void {
    if (this.resolving().has(report.id)) return;
    this.resolving.update(s => new Set(s).add(report.id));
    this.reports.resolve(report.id, acao).subscribe({
      next: () => {
        this.reported.update(list => list.filter(r => r.id !== report.id));
        this.reports.count.set(this.reported().length);
        if (this.expandedId() === report.id) this.expandedId.set(null);
        this.clearResolving(report.id);
        this.historyLoaded = false; // força recarregar o histórico ao abri-lo
        this.notify.success(acao === 'revisar'
          ? 'Questão dispensada da moderação.'
          : 'Questão removida do banco.');
      },
      error: () => {
        this.clearResolving(report.id);
        this.notify.error('Não foi possível resolver a denúncia. Tente novamente.');
      },
    });
  }

  protected isResolving(id: string): boolean {
    return this.resolving().has(id);
  }

  private clearResolving(id: string): void {
    this.resolving.update(s => { const n = new Set(s); n.delete(id); return n; });
  }
}
