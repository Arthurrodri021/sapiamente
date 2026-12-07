import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AdminProvasService } from '../../admin-provas.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ExamListItem, ProvaStatus } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/** Colunas ordenáveis da tabela de provas. */
type SortKey = 'name' | 'examType' | 'year' | 'questionsCount' | 'status';

/** Regex dos diacríticos combinantes (U+0300–U+036F) — remove acentos após NFD. */
const DIACRITICS = new RegExp('[\\u0300-\\u036f]', 'g');

/** Normaliza texto p/ busca: minúsculas + sem acentos (NFD → remove diacríticos). */
function norm(v: string | number | null | undefined): string {
  return (v ?? '').toString().toLowerCase().normalize('NFD').replace(DIACRITICS, '');
}

/**
 * Editar provas — lista TODAS as provas do sistema (inclusive seedadas, que não passaram
 * por upload) e abre a tela de Revisão existente para editar. Busca inteligente
 * (insensível a acento/caixa, por nome/código/tipo/ano/status) + ordenação por coluna,
 * aplicadas no cliente (a lista é pequena).
 */
@Component({
  selector: 'app-admin-editar-provas',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AdminSpinnerComponent],
  templateUrl: './admin-editar-provas.component.html',
})
export class AdminEditarProvasComponent implements OnInit {
  private api = inject(AdminProvasService);
  private notify = inject(NotificationService);

  protected exams = signal<ExamListItem[]>([]);
  protected loading = signal(true);
  protected q = signal('');
  protected statusFilter = signal<'' | ProvaStatus>('');
  /** Id da prova em exclusão (desabilita o botão da linha). */
  protected deletingId = signal<string | null>(null);
  /** Id da prova em exportação (desabilita o botão da linha). */
  protected exportingId = signal<string | null>(null);

  /** Ordenação por coluna. sortKey null = ordem original (mais recentes primeiro). */
  protected sortKey = signal<SortKey | null>(null);
  protected sortDir = signal<'asc' | 'desc'>('asc');

  protected readonly statuses: { id: '' | ProvaStatus; label: string }[] = [
    { id: '', label: 'Todas' },
    { id: 'PUBLISHED', label: 'Publicadas' },
    { id: 'DRAFT', label: 'Rascunho' },
    { id: 'SCHEDULED', label: 'Agendadas' },
  ];

  /**
   * Provas filtradas por busca inteligente + status, depois ordenadas.
   * Busca: insensível a acento/caixa, multi-termo (cada palavra deve casar em algum
   * campo — nome, código, tipo, ano ou status). Ex.: "enem 25 mat" acha "ENEM 2025 — Matemática".
   */
  protected filtered = computed(() => {
    const tokens = norm(this.q()).split(/\s+/).filter(Boolean);
    const st = this.statusFilter();
    const list = this.exams().filter(e => {
      const hay = norm(`${e.name} ${e.examCode} ${e.examType} ${e.year} ${this.statusLabel(e.status)}`);
      const matchTerm = tokens.every(t => hay.includes(t));
      const matchStatus = !st || e.status === st;
      return matchTerm && matchStatus;
    });
    return this.sortList(list);
  });

  /** Aplica a ordenação escolhida (estável; null = ordem original do backend). */
  private sortList(list: ExamListItem[]): ExamListItem[] {
    const key = this.sortKey();
    if (!key) return list;
    const dir = this.sortDir() === 'asc' ? 1 : -1;
    return [...list].sort((a, b) => {
      let cmp: number;
      if (key === 'name' || key === 'examType' || key === 'status') {
        cmp = norm(a[key]).localeCompare(norm(b[key]));
      } else {
        cmp = (Number(a[key]) || 0) - (Number(b[key]) || 0);
      }
      return cmp * dir;
    });
  }

  /** Clique no cabeçalho: alterna direção na mesma coluna; nova coluna começa asc. */
  /** Contagem por status para os chips de filtro (só exibição). */
  protected statusCount(id: '' | ProvaStatus): number {
    return id ? this.exams().filter(e => e.status === id).length : this.exams().length;
  }

  protected setSort(key: SortKey): void {
    if (this.sortKey() === key) {
      this.sortDir.update(d => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      this.sortKey.set(key);
      this.sortDir.set('asc');
    }
  }

  /** Ícone da seta de ordenação para o cabeçalho da coluna. */
  protected sortIcon(key: SortKey): string {
    if (this.sortKey() !== key) return 'unfold_more';
    return this.sortDir() === 'asc' ? 'arrow_upward' : 'arrow_downward';
  }

  ngOnInit(): void {
    this.load();
  }

  private load(): void {
    this.loading.set(true);
    this.api.listExams().subscribe({
      next: list => { this.exams.set(list); this.loading.set(false); },
      error: () => { this.notify.error('Não foi possível carregar as provas.'); this.loading.set(false); },
    });
  }

  /** Exclui a prova inteira (questões, alternativas, imagens e uploads) após confirmação. */
  protected deleteExam(e: ExamListItem): void {
    if (this.deletingId()) return;
    if (!confirm(`Excluir a prova "${e.name}" e todas as suas questões? Esta ação não pode ser desfeita.`)) return;
    this.deletingId.set(e.provaId);
    this.api.deleteProva(e.provaId).subscribe({
      next: () => {
        this.deletingId.set(null);
        this.exams.update(list => list.filter(x => x.provaId !== e.provaId));
        this.notify.success('Prova excluída.');
      },
      error: () => {
        this.deletingId.set(null);
        this.notify.error('Falha ao excluir a prova.');
      },
    });
  }

  /**
   * Exporta o conteúdo da prova no schema de importação (inverso do upload) e baixa
   * como {examCode}.json — o arquivo pode ser reimportado em "Inserir provas".
   */
  protected exportExam(e: ExamListItem): void {
    if (this.exportingId()) return;
    this.exportingId.set(e.provaId);
    this.api.exportExam(e.provaId).subscribe({
      next: json => {
        this.exportingId.set(null);
        const blob = new Blob([JSON.stringify(json, null, 2)], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${e.examCode || 'prova'}.json`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: () => {
        this.exportingId.set(null);
        this.notify.error('Falha ao exportar a prova.');
      },
    });
  }

  protected statusLabel(s: ProvaStatus): string {
    const map: Record<string, string> = {
      PUBLISHED: 'Publicada', DRAFT: 'Rascunho', SCHEDULED: 'Agendada',
      REVIEW_REQUIRED: 'Revisão', ERROR: 'Erro',
    };
    return map[s] ?? s;
  }
}
