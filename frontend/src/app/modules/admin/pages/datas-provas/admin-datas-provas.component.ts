import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminExamEvent, AdminExamEventPayload, AdminExamEventsService } from '../../admin-exam-events.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

interface EventForm {
  name: string;
  examType: string;
  date: string;
  details: string;
  active: boolean;
}

const EMPTY_FORM: EventForm = { name: '', examType: '', date: '', details: '', active: true };

/**
 * Datas de prova: cadastro das provas (ENEM, FUVEST, Etec…) que alimentam o popup de contagem
 * regressiva do aluno e o lembrete "prova chegando". Formulário de criar/editar + tabela.
 */
@Component({
  selector: 'app-admin-datas-provas',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-datas-provas.component.html',
})
export class AdminDatasProvasComponent implements OnInit {
  private readonly service = inject(AdminExamEventsService);
  private readonly notify = inject(NotificationService);

  protected readonly events = signal<AdminExamEvent[]>([]);
  protected readonly loading = signal(true);
  protected readonly loadError = signal(false);
  protected readonly saving = signal(false);
  protected readonly form = signal<EventForm>({ ...EMPTY_FORM });
  /** Id em edição (null = criando). */
  protected readonly editingId = signal<string | null>(null);

  protected readonly canSave = computed(() => {
    const f = this.form();
    return !this.saving() && f.name.trim().length > 0 && f.examType.trim().length > 0 && !!f.date;
  });

  /** yyyy-MM-dd de hoje (fuso BR) — provas anteriores aparecem como "Encerrada". */
  protected readonly today = new Date().toLocaleDateString('sv-SE', { timeZone: 'America/Sao_Paulo' });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.service.list().subscribe({
      next: list => { this.events.set(list); this.loading.set(false); },
      error: () => { this.loadError.set(true); this.loading.set(false); },
    });
  }

  protected updateForm<K extends keyof EventForm>(key: K, value: EventForm[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  protected edit(e: AdminExamEvent): void {
    this.editingId.set(e.id);
    this.form.set({ name: e.name, examType: e.examType, date: e.date, details: e.details ?? '', active: e.active });
  }

  protected cancelEdit(): void {
    this.editingId.set(null);
    this.form.set({ ...EMPTY_FORM });
  }

  protected save(): void {
    if (!this.canSave()) return;
    const f = this.form();
    const payload: AdminExamEventPayload = {
      name: f.name.trim(), examType: f.examType.trim(), date: f.date,
      details: f.details.trim() || null, active: f.active,
    };
    const id = this.editingId();
    this.saving.set(true);
    (id ? this.service.update(id, payload) : this.service.create(payload)).subscribe({
      next: saved => {
        this.saving.set(false);
        this.events.update(list => {
          const rest = list.filter(e => e.id !== saved.id);
          return [...rest, saved].sort((a, b) => a.date.localeCompare(b.date) || a.name.localeCompare(b.name));
        });
        this.notify.success(id ? 'Prova atualizada.' : 'Prova cadastrada.');
        this.cancelEdit();
      },
      error: err => {
        this.saving.set(false);
        this.notify.error(err?.error?.message ?? 'Não foi possível salvar a prova.');
      },
    });
  }

  protected remove(e: AdminExamEvent): void {
    const who = e.students > 0 ? ` ${e.students} aluno(s) marcaram esta prova.` : '';
    if (!confirm(`Excluir "${e.name}"?${who}`)) return;
    this.service.remove(e.id).subscribe({
      next: () => {
        this.events.update(list => list.filter(x => x.id !== e.id));
        if (this.editingId() === e.id) this.cancelEdit();
        this.notify.success('Prova excluída.');
      },
      error: () => this.notify.error('Não foi possível excluir a prova.'),
    });
  }

  protected formatDate(iso: string): string {
    const [y, m, d] = iso.split('-');
    return `${d}/${m}/${y}`;
  }
}
