import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AdminProvasService } from '../../admin-provas.service';
import { AdminTriService, EquatingImportResult } from '../../admin-tri.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminQuestion, MetaEntry, ProvaDetail } from '../../admin.models';
import { FormatTextPipe } from '../../../../shared/pipes/format-text.pipe';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/** Metadados editáveis da prova (espelho mutável do detalhe). */
interface EditableMeta {
  name: string;
  examType: string;
  year: number | null;
  examDay: number | null;
  durationMinutes: number | null;
  tags: string; // editado como lista separada por vírgula
  hasLanguageSelection: boolean;
}

/** Questão editável: acrescenta o campo transitório de tags (lista separada por vírgula). */
interface EditableQuestion extends AdminQuestion {
  tagsText: string;
}

/**
 * Revisão/edição de uma prova antes de publicar.
 * Permite editar metadados, adicionar/remover questões e alternativas, alternar
 * entre escolha única e múltipla, pré-visualizar como o aluno vê e publicar/excluir.
 */
@Component({
  selector: 'app-admin-prova-revisar',
  standalone: true,
  imports: [CommonModule, FormsModule, FormatTextPipe, AdminSpinnerComponent],
  templateUrl: './admin-prova-revisar.component.html',
  styleUrl: './admin-prova-revisar.component.scss',
})
export class AdminProvaRevisarComponent implements OnInit {
  private api = inject(AdminProvasService);
  private triApi = inject(AdminTriService);
  private notify = inject(NotificationService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  protected provaId = '';
  protected detail = signal<ProvaDetail | null>(null);
  protected loading = signal(true);
  protected savingId = signal<string | null>(null);
  protected publishing = signal(false);
  protected savingMeta = signal(false);
  protected deletingProva = signal(false);
  protected addingQuestion = signal(false);

  /** Questões editáveis (cópia mutável bindada via ngModel). */
  protected questions: EditableQuestion[] = [];

  /** Metadados editáveis (cópia mutável). */
  protected meta: EditableMeta = { name: '', examType: '', year: null, examDay: null, durationMinutes: null, tags: '', hasLanguageSelection: false };

  /** Questão em pré-visualização (modal); null = fechado. */
  protected preview = signal<AdminQuestion | null>(null);

  /** Token de cache-bust das imagens no preview: renovado a cada abertura para o admin ver
   *  a imagem sobrescrita na hora (a CDN cacheia por URL; mudar o ?v= força buscar os bytes atuais). */
  protected imgBust = signal(0);

  /** Import de coeficientes de equalização TRI (CSV gerado offline). */
  protected equatingUploading = signal(false);
  protected equatingResult = signal<EquatingImportResult | null>(null);

  /** Questão a destacar ao abrir (vinda de ?question=, ex.: link "Corrigir" das reportadas). */
  protected highlightId = signal<string | null>(null);

  protected readonly diffs = [
    { id: 'EASY', label: 'Fácil' },
    { id: 'MEDIUM', label: 'Média' },
    { id: 'HARD', label: 'Difícil' },
  ];

  ngOnInit(): void {
    this.provaId = this.route.snapshot.paramMap.get('provaId') ?? '';
    this.highlightId.set(this.route.snapshot.queryParamMap.get('question'));
    this.load();
  }

  /** Rola até a questão destacada (vinda de ?question=) e pisca o cartão. */
  private scrollToHighlight(): void {
    const id = this.highlightId();
    if (!id) return;
    setTimeout(() => {
      const el = document.getElementById('q-' + id);
      if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
      // Remove o destaque após a animação (não fica preso).
      setTimeout(() => this.highlightId.set(null), 2600);
    }, 60);
  }

  private load(): void {
    this.loading.set(true);
    this.api.getDetail(this.provaId).subscribe({
      next: d => {
        this.detail.set(d);
        this.questions = d.questions.map(q => this.toEditable(q));
        this.meta = {
          name: d.name ?? '',
          examType: d.examType ?? '',
          year: d.year,
          examDay: d.examDay,
          durationMinutes: d.durationMinutes,
          tags: (d.tags ?? []).join(', '),
          hasLanguageSelection: d.hasLanguageSelection ?? false,
        };
        this.loading.set(false);
        this.scrollToHighlight();
      },
      error: () => {
        this.notify.error('Não foi possível carregar a prova.');
        this.loading.set(false);
      },
    });
  }

  /** Cópia mutável de uma questão vinda do servidor (deep-copy de alternativas/metadados). */
  private toEditable(q: AdminQuestion): EditableQuestion {
    return {
      ...q,
      answers: q.answers.map(a => ({ ...a })),
      tags: [...(q.tags ?? [])],
      tagsText: (q.tags ?? []).join(', '),
      metadata: (q.metadata ?? []).map(m => ({ ...m })),
      internalNote: q.internalNote ?? null,
    };
  }

  // ── Metadados internos da questão (admin-only) ──────────────────────────────
  protected addMeta(q: EditableQuestion): void {
    q.metadata = [...q.metadata, { key: '', value: '' }];
  }

  protected removeMeta(q: EditableQuestion, index: number): void {
    q.metadata.splice(index, 1);
  }

  // ── Metadados da prova ──────────────────────────────────────────────────────
  protected saveMetadata(): void {
    if (this.savingMeta()) return;
    if (!this.meta.name.trim()) {
      this.notify.error('O nome da prova é obrigatório.');
      return;
    }
    this.savingMeta.set(true);
    const tags = this.meta.tags.split(',').map(t => t.trim()).filter(Boolean);
    this.api.updateMetadata(this.provaId, {
      name: this.meta.name.trim(),
      examType: this.meta.examType.trim(),
      year: this.meta.year,
      examDay: this.meta.examDay,
      durationMinutes: this.meta.durationMinutes,
      tags,
      hasLanguageSelection: this.meta.hasLanguageSelection,
    }).subscribe({
      next: () => {
        this.notify.success('Dados da prova salvos.');
        const d = this.detail();
        if (d) this.detail.set({ ...d, name: this.meta.name.trim(), examType: this.meta.examType.trim(),
          year: this.meta.year, examDay: this.meta.examDay, durationMinutes: this.meta.durationMinutes,
          hasLanguageSelection: this.meta.hasLanguageSelection, tags });
        this.savingMeta.set(false);
      },
      error: err => {
        this.notify.error(err?.error?.message ?? 'Falha ao salvar os dados da prova.');
        this.savingMeta.set(false);
      },
    });
  }

  // ── Questão: dificuldade / tipo / gabarito ──────────────────────────────────
  protected setDifficulty(q: AdminQuestion, diff: string): void {
    q.difficulty = diff;
  }

  protected isMultiple(q: AdminQuestion): boolean {
    return q.questionType === 'multiple';
  }

  /** Alterna entre única e múltipla. Ao voltar para única, mantém só a 1ª correta. */
  protected setType(q: AdminQuestion, type: 'single' | 'multiple'): void {
    q.questionType = type;
    if (type === 'single') {
      let seen = false;
      q.answers.forEach(a => {
        if (a.correct && !seen) { seen = true; } else { a.correct = false; }
      });
    }
  }

  /** Marca/desmarca o gabarito respeitando o tipo da questão. */
  protected toggleCorrect(q: AdminQuestion, index: number): void {
    if (this.isMultiple(q)) {
      q.answers[index].correct = !q.answers[index].correct;
    } else {
      q.answers.forEach((a, i) => (a.correct = i === index));
    }
  }

  // ── Alternativas ────────────────────────────────────────────────────────────
  protected addAlternative(q: AdminQuestion): void {
    const label = String.fromCharCode(65 + q.answers.length); // A, B, C…
    q.answers.push({ id: `new-${Date.now()}-${q.answers.length}`, label, text: '', correct: false, position: q.answers.length, comment: null });
  }

  protected removeAlternative(q: AdminQuestion, index: number): void {
    if (q.answers.length <= 2) {
      this.notify.error('A questão precisa de pelo menos duas alternativas.');
      return;
    }
    q.answers.splice(index, 1);
    // Reetiqueta A, B, C… e reposiciona.
    q.answers.forEach((a, i) => { a.label = String.fromCharCode(65 + i); a.position = i; });
  }

  // ── Salvar questão ──────────────────────────────────────────────────────────
  protected saveQuestion(q: EditableQuestion): void {
    if (this.savingId()) return;
    const correct = q.answers.filter(a => a.correct).length;
    // correct === 0 é permitido: questão anulada (sem gabarito) pode ser salva.
    if (!this.isMultiple(q) && correct > 1) {
      this.notify.error('Questão de escolha única deve ter exatamente uma alternativa correta.');
      return;
    }
    // Metadados chave-valor: descarta chave em branco e faz dedupe (last-wins), espelhando o backend.
    const metaMap = new Map<string, string>();
    for (const m of q.metadata) {
      const key = (m.key ?? '').trim();
      if (!key) continue;
      metaMap.set(key, (m.value ?? '').trim());
    }
    const metadata: MetaEntry[] = Array.from(metaMap, ([key, value]) => ({ key, value }));
    const tags = q.tagsText.split(',').map(t => t.trim()).filter(Boolean);

    this.savingId.set(q.id);
    this.api.updateQuestion(this.provaId, q.id, {
      statement: q.statement,
      difficulty: q.difficulty,
      subject: q.subject,
      questionType: q.questionType,
      answers: q.answers.map(a => ({ label: a.label, text: a.text, correct: a.correct, comment: a.comment })),
      tags,
      internalNote: q.internalNote?.trim() || null,
      metadata,
    }).subscribe({
      next: saved => {
        // Sincroniza os ids reais das alternativas recriadas no servidor.
        const idx = this.questions.findIndex(x => x.id === q.id);
        if (idx >= 0) this.questions[idx] = this.toEditable(saved);
        this.notify.success(`Questão ${q.code} salva.`);
        this.savingId.set(null);
      },
      error: err => {
        this.notify.error(err?.error?.message ?? 'Falha ao salvar a questão.');
        this.savingId.set(null);
      },
    });
  }

  // ── Adicionar / remover questão ─────────────────────────────────────────────
  protected addQuestion(): void {
    if (this.addingQuestion()) return;
    this.addingQuestion.set(true);
    this.api.addQuestion(this.provaId).subscribe({
      next: q => {
        this.questions.push(this.toEditable(q));
        this.notify.success('Questão adicionada. Preencha e salve.');
        this.addingQuestion.set(false);
        setTimeout(() => window.scrollTo({ top: document.body.scrollHeight, behavior: 'smooth' }), 0);
      },
      error: () => { this.notify.error('Falha ao adicionar questão.'); this.addingQuestion.set(false); },
    });
  }

  protected deleteQuestion(q: AdminQuestion): void {
    if (!confirm(`Remover a questão ${q.code}? Esta ação não pode ser desfeita.`)) return;
    this.api.deleteQuestion(this.provaId, q.id).subscribe({
      next: () => {
        this.questions = this.questions.filter(x => x.id !== q.id);
        this.notify.success('Questão removida.');
      },
      error: () => this.notify.error('Falha ao remover questão.'),
    });
  }

  // ── Excluir prova ───────────────────────────────────────────────────────────
  protected deleteProva(): void {
    const d = this.detail();
    if (!d) return;
    if (!confirm(`Excluir a prova "${d.name}" e todas as suas questões? Esta ação não pode ser desfeita.`)) return;
    this.deletingProva.set(true);
    this.api.deleteProva(this.provaId).subscribe({
      next: () => {
        this.notify.success('Prova excluída.');
        this.router.navigate(['/admin', 'provas']);
      },
      error: () => { this.notify.error('Falha ao excluir a prova.'); this.deletingProva.set(false); },
    });
  }

  // ── Pré-visualização (modal) ────────────────────────────────────────────────
  protected openPreview(q: AdminQuestion): void {
    this.imgBust.set(Date.now()); // renova o ?v= para buscar a imagem mais recente
    this.preview.set(q);
    // Re-renderiza fórmulas LaTeX no conteúdo do modal.
    setTimeout(() => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(), 0);
  }

  protected closePreview(): void {
    this.preview.set(null);
  }

  // ── Publicar / voltar ───────────────────────────────────────────────────────
  protected publish(): void {
    if (this.publishing()) return;
    this.publishing.set(true);
    this.api.updateStatus(this.provaId, 'PUBLISHED').subscribe({
      next: () => {
        this.notify.success('Prova publicada.');
        this.router.navigate(['/admin', 'provas']);
      },
      error: () => { this.notify.error('Falha ao publicar.'); this.publishing.set(false); },
    });
  }

  protected back(): void {
    this.router.navigate(['/admin', 'provas']);
  }

  protected diffClass(d: string): string {
    if (d === 'EASY') return 'facil';
    if (d === 'HARD') return 'dificil';
    return 'media';
  }

  /** Copia o código da questão (question_code) para a área de transferência. */
  protected copyCode(code: string): void {
    if (!code) return;
    navigator.clipboard?.writeText(code).then(
      () => this.notify.success(`Código copiado: ${code}`),
      () => this.notify.error('Não foi possível copiar o código.'),
    );
  }

  /** Envia o CSV de coeficientes de equalização (area;slope;intercept;r;rmse;n) desta prova. */
  protected onEquatingFile(evt: Event): void {
    const input = evt.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.equatingUploading.set(true);
    this.triApi.importEquating(this.provaId, file).subscribe({
      next: (res) => {
        this.equatingResult.set(res);
        this.equatingUploading.set(false);
        this.notify.success(`Equalização importada: ${res.imported} área(s).`);
        input.value = '';
      },
      error: (e) => {
        this.equatingUploading.set(false);
        this.notify.error(e?.error?.message ?? 'Falha ao importar coeficientes de equalização.');
        input.value = '';
      },
    });
  }
}
