import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminChallengesService, ChallengePayload } from '../../admin-challenges.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminChallenge, ChallengeGoalType, ChallengeScope } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

interface ChallengeForm {
  code: string;
  title: string;
  description: string;
  scope: ChallengeScope;
  goalType: ChallengeGoalType;
  goalTarget: number | null;
  contentFilter: string;
  rewardXp: number | null;
  rewardCoins: number | null;
  startsAt: string;
  endsAt: string;
  active: boolean;
}

const EMPTY_FORM: ChallengeForm = {
  code: '', title: '', description: '', scope: 'DAILY', goalType: 'ANSWER_QUESTIONS',
  goalTarget: null, contentFilter: '', rewardXp: 0, rewardCoins: 0, startsAt: '', endsAt: '', active: true,
};

/** Rótulos legíveis das metas (o backend valida um catálogo aberto). */
const GOAL_LABELS: Record<ChallengeGoalType, string> = {
  ANSWER_QUESTIONS: 'Responder questões',
  FINISH_SIMULADO: 'Finalizar simulados',
  CORRECT_STREAK: 'Sequência de acertos',
  KEEP_STREAK: 'Manter ofensiva (dias)',
};

/** Metas baseadas em questão que aceitam filtro de conteúdo (disciplina). Espelha o backend. */
const CONTENT_AWARE_GOALS: ReadonlySet<ChallengeGoalType> = new Set<ChallengeGoalType>([
  'ANSWER_QUESTIONS', 'CORRECT_STREAK',
]);

/** Desafios (scaffold CRUD admin): formulário de criação/edição + tabela com ativar/remover. */
@Component({
  selector: 'app-admin-desafios',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-desafios.component.html',
  styleUrl: './admin-desafios.component.scss',
})
export class AdminDesafiosComponent implements OnInit {
  private api = inject(AdminChallengesService);
  private notify = inject(NotificationService);

  protected challenges = signal<AdminChallenge[]>([]);
  protected subjects = signal<string[]>([]);
  protected loading = signal(true);
  protected loadError = signal(false);
  protected saving = signal(false);
  protected editingId = signal<string | null>(null);
  protected form = signal<ChallengeForm>({ ...EMPTY_FORM });

  protected readonly scopes: ChallengeScope[] = ['DAILY', 'WEEKLY'];
  protected readonly goalTypes = Object.keys(GOAL_LABELS) as ChallengeGoalType[];
  protected readonly scopeLabel: Record<ChallengeScope, string> = { DAILY: 'Diário', WEEKLY: 'Semanal' };
  protected readonly goalLabel = GOAL_LABELS;

  /** O campo de conteúdo só aparece para metas baseadas em questão. */
  protected readonly contentAware = computed(() => CONTENT_AWARE_GOALS.has(this.form().goalType));

  ngOnInit(): void {
    this.load();
    this.api.subjects().subscribe({ next: s => this.subjects.set(s), error: () => this.subjects.set([]) });
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list().subscribe({
      next: list => {
        this.challenges.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected canSave = computed(() => {
    const f = this.form();
    if (this.saving()) return false;
    if (f.code.trim().length < 3 || f.title.trim().length < 3) return false;
    if (f.goalTarget === null || f.goalTarget < 1) return false;
    if (f.rewardXp === null || f.rewardXp < 0) return false;
    if (f.rewardCoins === null || f.rewardCoins < 0) return false;
    if (f.startsAt && f.endsAt && f.endsAt < f.startsAt) return false;
    return true;
  });

  protected updateForm<K extends keyof ChallengeForm>(key: K, value: ChallengeForm[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  private buildPayload(f: ChallengeForm): ChallengePayload {
    // Filtro de conteúdo só faz sentido para metas de questão; nas demais, vai null.
    const contentFilter = CONTENT_AWARE_GOALS.has(f.goalType) ? (f.contentFilter.trim() || null) : null;
    return {
      code: f.code.trim(),
      title: f.title.trim(),
      description: f.description.trim() || null,
      scope: f.scope,
      goalType: f.goalType,
      goalTarget: f.goalTarget!,
      contentFilter,
      rewardXp: f.rewardXp!,
      rewardCoins: f.rewardCoins!,
      startsAt: f.startsAt || null,
      endsAt: f.endsAt || null,
      active: f.active,
    };
  }

  protected save(): void {
    if (!this.canSave()) return;
    const payload = this.buildPayload(this.form());
    const editing = this.editingId();
    this.saving.set(true);

    const done = (saved: AdminChallenge, verb: string) => {
      this.challenges.update(list => editing
        ? list.map(c => (c.id === saved.id ? saved : c))
        : [saved, ...list]);
      this.resetForm();
      this.saving.set(false);
      this.notify.success(`Desafio ${saved.code} ${verb}.`);
    };
    const fail = (err: { status?: number }) => {
      this.saving.set(false);
      this.notify.error(err?.status === 409
        ? 'Já existe um desafio com esse código.'
        : 'Não foi possível salvar o desafio. Tente novamente.');
    };

    if (editing) {
      this.api.update(editing, payload).subscribe({ next: c => done(c, 'atualizado'), error: fail });
    } else {
      this.api.create(payload).subscribe({ next: c => done(c, 'criado'), error: fail });
    }
  }

  protected edit(c: AdminChallenge): void {
    this.editingId.set(c.id);
    this.form.set({
      code: c.code,
      title: c.title,
      description: c.description ?? '',
      scope: c.scope,
      goalType: c.goalType,
      goalTarget: c.goalTarget,
      contentFilter: c.contentFilter ?? '',
      rewardXp: c.rewardXp,
      rewardCoins: c.rewardCoins,
      startsAt: c.startsAt ?? '',
      endsAt: c.endsAt ?? '',
      active: c.active,
    });
  }

  protected resetForm(): void {
    this.editingId.set(null);
    this.form.set({ ...EMPTY_FORM });
  }

  protected remove(c: AdminChallenge): void {
    this.api.remove(c.id).subscribe({
      next: () => {
        this.challenges.update(list => list.filter(x => x.id !== c.id));
        if (this.editingId() === c.id) this.resetForm();
        this.notify.success(`Desafio ${c.code} removido.`);
      },
      error: () => this.notify.error('Não foi possível remover o desafio. Tente novamente.'),
    });
  }

  protected toggleActive(c: AdminChallenge): void {
    this.api.setActive(c.id, !c.active).subscribe({
      next: saved => {
        this.challenges.update(list => list.map(x => (x.id === saved.id ? saved : x)));
        this.notify.success(`Desafio ${saved.code} ${saved.active ? 'ativado' : 'desativado'}.`);
      },
      error: () => this.notify.error('Não foi possível alterar o status. Tente novamente.'),
    });
  }
}
