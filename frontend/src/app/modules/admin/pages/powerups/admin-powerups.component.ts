import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminPowerUpsService, PowerUpPayload } from '../../admin-powerups.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminPowerUp } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

interface PowerUpForm {
  code: string;
  name: string;
  description: string;
  icon: string;
  rarity: string;
  weight: number | null;
  freeOnly: boolean;
  active: boolean;
  position: number | null;
}

const EMPTY_FORM: PowerUpForm = {
  code: '', name: '', description: '', icon: '', rarity: 'COMMON',
  weight: 100, freeOnly: false, active: true, position: 0,
};

/** Catálogo de power-ups da Trilha (ADMIN): criar, editar, ativar/desativar e remover. */
@Component({
  selector: 'app-admin-powerups',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-powerups.component.html',
})
export class AdminPowerUpsComponent implements OnInit {
  private api = inject(AdminPowerUpsService);
  private notify = inject(NotificationService);

  protected items = signal<AdminPowerUp[]>([]);
  protected loading = signal(true);
  protected loadError = signal(false);
  protected saving = signal(false);
  protected form = signal<PowerUpForm>({ ...EMPTY_FORM });
  /** Código em edição (null = criando um novo). */
  protected editingCode = signal<string | null>(null);

  protected readonly rarities = ['COMMON', 'RARE', 'EPIC'];

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list().subscribe({
      next: list => { this.items.set(list); this.loading.set(false); },
      error: () => { this.loadError.set(true); this.loading.set(false); },
    });
  }

  protected canSave = computed(() => {
    const f = this.form();
    return !this.saving()
      && f.code.trim().length >= 2
      && f.name.trim().length >= 2
      && f.weight !== null && f.weight >= 0;
  });

  protected updateForm<K extends keyof PowerUpForm>(key: K, value: PowerUpForm[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  protected edit(p: AdminPowerUp): void {
    this.editingCode.set(p.code);
    this.form.set({
      code: p.code, name: p.name, description: p.description ?? '', icon: p.icon ?? '',
      rarity: p.rarity, weight: p.weight, freeOnly: p.freeOnly, active: p.active, position: p.position,
    });
  }

  protected cancelEdit(): void {
    this.editingCode.set(null);
    this.form.set({ ...EMPTY_FORM });
  }

  protected save(): void {
    if (!this.canSave()) return;
    const f = this.form();
    const payload: PowerUpPayload = {
      code: f.code.trim(),
      name: f.name.trim(),
      description: f.description.trim() || null,
      icon: f.icon.trim() || null,
      rarity: f.rarity,
      weight: f.weight ?? 0,
      freeOnly: f.freeOnly,
      active: f.active,
      position: f.position ?? 0,
    };
    this.saving.set(true);

    const editing = this.editingCode();
    const req$ = editing
      ? this.api.update(editing, payload)
      : this.api.create(payload);

    req$.subscribe({
      next: saved => {
        this.items.update(list => {
          const rest = list.filter(p => p.code !== saved.code);
          return [...rest, saved].sort((a, b) => a.position - b.position);
        });
        this.cancelEdit();
        this.saving.set(false);
        this.notify.success(`Power-up ${saved.name} ${editing ? 'salvo' : 'criado'}.`);
      },
      error: err => {
        this.saving.set(false);
        this.notify.error(err?.status === 409
          ? 'Já existe um power-up com esse código.'
          : 'Não foi possível salvar o power-up. Tente novamente.');
      },
    });
  }

  protected toggleActive(p: AdminPowerUp): void {
    this.api.setActive(p.code, !p.active).subscribe({
      next: saved => this.items.update(list => list.map(x => x.code === saved.code ? saved : x)),
      error: () => this.notify.error('Não foi possível alterar o status.'),
    });
  }

  protected remove(p: AdminPowerUp): void {
    if (!confirm(`Remover o power-up "${p.name}"? Esta ação não pode ser desfeita.`)) return;
    this.api.remove(p.code).subscribe({
      next: () => {
        this.items.update(list => list.filter(x => x.code !== p.code));
        if (this.editingCode() === p.code) this.cancelEdit();
        this.notify.success(`Power-up ${p.name} removido.`);
      },
      error: () => this.notify.error('Não foi possível remover o power-up.'),
    });
  }
}
