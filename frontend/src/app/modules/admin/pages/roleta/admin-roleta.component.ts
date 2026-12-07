import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NgApexchartsModule } from 'ng-apexcharts';
import { AdminRoletaService, RoletaTrilhaPayload, SubjectOverridePayload } from '../../admin-roleta.service';
import { NotificationService } from '../../../../core/services/notification.service';
import {
  RoletaMetrics, RoletaPlanGate, RoletaQuestionRef, RoletaQuestionSearchItem,
  RoletaSelectionMode, RoletaTrilhaAdmin,
} from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

interface RoletaForm {
  name: string;
  emoji: string;
  description: string;
  area: string;
  planGate: RoletaPlanGate;
  selectionMode: RoletaSelectionMode;
  tagsText: string;
  questions: RoletaQuestionRef[];
  active: boolean;
}

const EMPTY_FORM: RoletaForm = {
  name: '', emoji: '📖', description: '', area: '', planGate: 'FREE',
  selectionMode: 'TAGS', tagsText: '', questions: [], active: true,
};

interface SubjectForm {
  name: string;
  emoji: string;
  description: string;
  planGate: RoletaPlanGate;
}

/** Roleta (admin): CRUD das roletas curadas + aba de métricas de jogadas. */
@Component({
  selector: 'app-admin-roleta',
  standalone: true,
  imports: [CommonModule, FormsModule, NgApexchartsModule, AdminSpinnerComponent],
  templateUrl: './admin-roleta.component.html',
})
export class AdminRoletaComponent implements OnInit {
  private api = inject(AdminRoletaService);
  private notify = inject(NotificationService);

  protected tab = signal<'trilhas' | 'metricas'>('trilhas');

  // CRUD
  protected trilhas = signal<RoletaTrilhaAdmin[]>([]);
  protected loading = signal(true);
  protected loadError = signal(false);
  protected saving = signal(false);
  protected editingId = signal<string | null>(null);
  protected form = signal<RoletaForm>({ ...EMPTY_FORM });

  // Modal de edição de trilha por disciplina (fora do card inline).
  protected subjectModal = signal<RoletaTrilhaAdmin | null>(null);
  protected subjectForm = signal<SubjectForm>({ name: '', emoji: '📖', description: '', planGate: 'FREE' });
  protected savingSubject = signal(false);

  // Picker de questões (modo QUESTIONS)
  protected pickerSubject = signal('');
  protected pickerTag = signal('');
  protected pickerQuery = signal('');
  protected pickerResults = signal<RoletaQuestionSearchItem[]>([]);
  protected searching = signal(false);

  // Métricas
  protected metrics = signal<RoletaMetrics[]>([]);
  protected loadingMetrics = signal(false);

  /** Paleta de emojis para a roleta (temas de estudo/gamificação). */
  protected readonly emojiOptions = [
    '📖', '📚', '📝', '✍️', '🌍', '🗺️', '🏛️', '📜',
    '🔢', '🧮', '📐', '📊', '🧪', '⚗️', '🔬', '🧬',
    '🧠', '💡', '🚀', '⚡', '🎯', '🏆', '🔭', '💻',
    '⚛️', '🩺', '⚖️', '🎨', '🎵', '🌱', '🧲', '🩻',
  ];

  protected readonly areas = ['', 'LINGUAGENS', 'HUMANAS', 'EXATAS'];
  protected readonly areaLabel: Record<string, string> = {
    '': 'Auto', LINGUAGENS: 'Linguagens', HUMANAS: 'Humanas', EXATAS: 'Exatas',
  };

  ngOnInit(): void {
    this.load();
  }

  protected setTab(t: 'trilhas' | 'metricas'): void {
    this.tab.set(t);
    if (t === 'metricas' && this.metrics().length === 0) this.loadMetrics();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list().subscribe({
      next: list => { this.trilhas.set(list); this.loading.set(false); },
      error: () => { this.loadError.set(true); this.loading.set(false); },
    });
  }

  private loadMetrics(): void {
    this.loadingMetrics.set(true);
    this.api.metrics().subscribe({
      next: list => { this.metrics.set(list); this.loadingMetrics.set(false); },
      error: () => { this.notify.error('Não foi possível carregar as métricas.'); this.loadingMetrics.set(false); },
    });
  }

  protected updateForm<K extends keyof RoletaForm>(key: K, value: RoletaForm[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  protected canSave = computed(() => {
    const f = this.form();
    if (this.saving() || f.name.trim().length < 2) return false;
    if (f.selectionMode === 'TAGS') return f.tagsText.split(',').map(t => t.trim()).filter(Boolean).length > 0;
    return f.questions.length > 0;
  });

  private buildPayload(f: RoletaForm): RoletaTrilhaPayload {
    return {
      name: f.name.trim(),
      emoji: f.emoji.trim() || '📖',
      description: f.description.trim() || null,
      area: f.area || null,
      planGate: f.planGate,
      selectionMode: f.selectionMode,
      tags: f.selectionMode === 'TAGS' ? f.tagsText.split(',').map(t => t.trim()).filter(Boolean) : [],
      questionIds: f.selectionMode === 'QUESTIONS' ? f.questions.map(q => q.id) : [],
      active: f.active,
    };
  }

  protected save(): void {
    if (!this.canSave()) return;
    const payload = this.buildPayload(this.form());
    const editing = this.editingId();
    this.saving.set(true);

    const done = (saved: RoletaTrilhaAdmin, verb: string) => {
      this.trilhas.update(list => editing
        ? list.map(t => (t.id === saved.id ? saved : t))
        : [...list, saved]);
      this.resetForm();
      this.saving.set(false);
      this.notify.success(`Trilha ${saved.name} ${verb}.`);
    };
    const fail = () => {
      this.saving.set(false);
      this.notify.error('Não foi possível salvar a roleta. Verifique os campos e tente novamente.');
    };

    if (editing) {
      this.api.update(editing, payload).subscribe({ next: t => done(t, 'atualizada'), error: fail });
    } else {
      this.api.create(payload).subscribe({ next: t => done(t, 'criada'), error: fail });
    }
  }

  protected edit(t: RoletaTrilhaAdmin): void {
    if (!t.managed) { this.openSubjectModal(t); return; }
    this.editingId.set(t.id);
    this.form.set({
      name: t.name,
      emoji: t.emoji || '📖',
      description: t.description ?? '',
      area: t.area ?? '',
      planGate: t.planGate,
      selectionMode: t.selectionMode,
      tagsText: (t.tags ?? []).join(', '),
      questions: (t.questions ?? []).map(q => ({ ...q })),
      active: t.active,
    });
    this.pickerResults.set([]);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  protected resetForm(): void {
    this.editingId.set(null);
    this.form.set({ ...EMPTY_FORM });
    this.pickerResults.set([]);
  }

  // ── Modal: editar trilha por disciplina (nome/emoji/descrição/plano) ────────
  protected openSubjectModal(t: RoletaTrilhaAdmin): void {
    this.subjectModal.set(t);
    this.subjectForm.set({
      name: t.name,
      emoji: t.emoji || '📖',
      description: t.description ?? '',
      planGate: t.planGate,
    });
  }

  protected closeSubjectModal(): void {
    this.subjectModal.set(null);
  }

  protected updateSubjectForm<K extends keyof SubjectForm>(key: K, value: SubjectForm[K]): void {
    this.subjectForm.update(f => ({ ...f, [key]: value }));
  }

  protected saveSubject(): void {
    const t = this.subjectModal();
    if (!t || this.savingSubject()) return;
    const f = this.subjectForm();
    if (f.name.trim().length < 2) { this.notify.error('Informe o nome da trilha.'); return; }
    const payload: SubjectOverridePayload = {
      subject: t.id,
      name: f.name.trim() || null,
      emoji: f.emoji.trim() || null,
      description: f.description.trim() || null,
      planGate: f.planGate,
    };
    this.savingSubject.set(true);
    this.api.saveSubjectOverride(payload).subscribe({
      next: () => {
        this.trilhas.update(list => list.map(x => (x.id === t.id
          ? { ...x, name: payload.name || x.name, emoji: payload.emoji || x.emoji,
              description: payload.description ?? '', planGate: f.planGate, overridden: true }
          : x)));
        this.savingSubject.set(false);
        this.closeSubjectModal();
        this.notify.success('Trilha por disciplina atualizada.');
      },
      error: () => { this.savingSubject.set(false); this.notify.error('Não foi possível salvar a trilha.'); },
    });
  }

  protected resetSubject(t: RoletaTrilhaAdmin): void {
    if (!confirm(`Restaurar a trilha "${t.name}" ao padrão automático?`)) return;
    this.api.resetSubject(t.id).subscribe({
      next: () => { this.notify.success('Trilha restaurada.'); this.load(); },
      error: () => this.notify.error('Não foi possível restaurar a trilha.'),
    });
  }

  protected remove(t: RoletaTrilhaAdmin): void {
    if (!confirm(`Remover a roleta "${t.name}"?`)) return;
    this.api.remove(t.id).subscribe({
      next: () => {
        this.trilhas.update(list => list.filter(x => x.id !== t.id));
        if (this.editingId() === t.id) this.resetForm();
        this.notify.success(`Trilha ${t.name} removida.`);
      },
      error: () => this.notify.error('Não foi possível remover a roleta.'),
    });
  }

  // ── Picker de questões ──────────────────────────────────────────────────────
  protected searchQuestions(): void {
    this.searching.set(true);
    this.api.searchQuestions(this.pickerSubject().trim(), this.pickerTag().trim(), this.pickerQuery().trim())
      .subscribe({
        next: res => { this.pickerResults.set(res); this.searching.set(false); },
        error: () => { this.notify.error('Falha na busca de questões.'); this.searching.set(false); },
      });
  }

  protected addQuestion(q: RoletaQuestionSearchItem): void {
    const f = this.form();
    if (f.questions.some(x => x.id === q.id)) return;
    this.updateForm('questions', [...f.questions, {
      id: q.id, code: q.code, subject: q.subject, difficulty: q.difficulty, statementPreview: q.statementPreview,
    }]);
  }

  protected removeQuestion(id: string): void {
    this.updateForm('questions', this.form().questions.filter(q => q.id !== id));
  }

  protected isSelected(id: string): boolean {
    return this.form().questions.some(q => q.id === id);
  }

  // ── Gráfico de métricas (jogadas por roleta) ────────────────────────────────
  protected chartSeries = computed(() => [{
    name: 'Jogadas',
    data: this.metrics().map(m => m.totalPlays),
  }]);

  protected chartXAxis = computed(() => ({
    categories: this.metrics().map(m => m.name),
    labels: { rotate: -30, hideOverlappingLabels: true, style: { fontSize: '11px', fontFamily: 'Roboto, sans-serif' } },
    axisBorder: { show: false },
    axisTicks: { show: false },
  }));

  readonly chartOptions = {
    chart: { type: 'bar' as const, height: 280, toolbar: { show: false }, zoom: { enabled: false } },
    plotOptions: { bar: { borderRadius: 4, columnWidth: '55%' } },
    dataLabels: { enabled: false },
    colors: ['#087B7D'],
    yaxis: {
      min: 0, forceNiceScale: true,
      labels: { formatter: (v: number) => String(Math.round(v)), style: { fontSize: '11px' } },
    },
    grid: { borderColor: '#e0e8e7', strokeDashArray: 4 },
    tooltip: { y: { formatter: (v: number) => `${Math.round(v)} jogada(s)` } },
  };
}
