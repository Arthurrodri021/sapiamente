import { Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { Router } from '@angular/router';
import { ExamEventsService, StudentExamEvent } from '../../../core/services/exam-events.service';
import { RewardService } from '../../../core/services/reward.service';
import { NotificationService } from '../../../core/services/notification.service';
import { PushNotificationService } from '../../../core/services/push-notification.service';

/**
 * Popup das datas de prova, ao entrar no app (1× por dia):
 * - se o aluno já escolheu as provas → contagem regressiva de cada uma;
 * - se ainda não → lista das provas futuras para ele marcar quais vai prestar ("Agora não" adia 7 dias).
 * Quando mostrar é decidido no SERVIDOR, por usuário (`popup` do GET /exam-events); fechar avisa o
 * servidor. Espera o modal do presente diário fechar para não empilhar. O Perfil reabre no modo de edição.
 */
@Component({
  selector: 'app-exam-countdown',
  standalone: true,
  templateUrl: './exam-countdown.component.html',
  styleUrl: './exam-countdown.component.scss',
})
export class ExamCountdownComponent implements OnInit {
  private readonly examEvents = inject(ExamEventsService);
  private readonly rewards = inject(RewardService);
  private readonly notify = inject(NotificationService);
  private readonly router = inject(Router);
  protected readonly push = inject(PushNotificationService);

  protected readonly open = signal(false);
  protected readonly mode = signal<'countdown' | 'choose'>('countdown');
  protected readonly picked = signal<Set<string>>(new Set());
  protected readonly saving = signal(false);

  /** Convite para ativar os avisos de "prova chegando" (navegador suporta e ainda não ativou/bloqueou). */
  protected readonly canOfferPush = computed(() =>
    this.push.supported() && !this.push.subscribed() && this.push.permission() !== 'denied');

  /** Não empilha com o presente diário: aparece quando ele fecha. */
  protected readonly visible = computed(() => this.open() && !this.rewards.open());

  protected readonly events = computed(() => this.examEvents.data()?.events ?? []);
  protected readonly mine = computed(() => this.events().filter(e => e.selected));

  constructor() {
    // "Editar minhas provas" (Perfil) → abre no modo escolher, mesmo que já tenha visto hoje.
    effect(() => {
      const n = this.examEvents.editorRequested();
      if (n === 0) return;
      untracked(() => {
        const start = () => this.openChooser();
        if (this.examEvents.data()) start();
        else this.examEvents.load().subscribe({ next: start, error: () => {} });
      });
    });
  }

  ngOnInit(): void {
    this.push.init().catch(() => { /* sem push: só não oferece o convite */ });
    this.examEvents.load().subscribe({
      next: d => {
        if (d.popup === 'COUNTDOWN') {
          this.mode.set('countdown');
          this.open.set(true);
        } else if (d.popup === 'CHOOSE') {
          this.openChooser();
        }
      },
      error: () => { /* silencioso — não bloqueia o app */ },
    });
  }

  protected toggle(e: StudentExamEvent): void {
    this.picked.update(s => {
      const next = new Set(s);
      if (next.has(e.id)) next.delete(e.id); else next.add(e.id);
      return next;
    });
  }

  protected save(): void {
    if (this.saving()) return;
    this.saving.set(true);
    this.examEvents.saveMine([...this.picked()]).subscribe({
      next: d => {
        this.saving.set(false);
        if (d.hasSelection) {
          this.mode.set('countdown');
        } else {
          this.close();
        }
        this.notify.success(d.hasSelection ? 'Provas salvas! Vamos contar os dias juntos.' : 'Provas atualizadas.');
      },
      error: () => {
        this.saving.set(false);
        this.notify.error('Não foi possível salvar suas provas.');
      },
    });
  }

  /** Ativa as notificações do navegador (precisa ser a partir do clique do aluno). */
  protected async enablePush(): Promise<void> {
    const r = await this.push.enable();
    if (r === 'subscribed') this.notify.success('Pronto! Vamos te avisar quando a prova estiver chegando. 🔔');
    else if (r === 'denied') this.notify.error('O navegador bloqueou as notificações. Libere nas configurações do site.');
    else if (r === 'disabled') this.notify.info('Os avisos ainda não estão disponíveis neste ambiente.');
    else if (r === 'error') this.notify.error('Não foi possível ativar os avisos.');
  }

  protected edit(): void {
    this.openChooser();
  }

  /** Fecha e avisa o servidor (não mostra de novo hoje; sem provas escolhidas, adia 7 dias). */
  protected close(): void {
    this.open.set(false);
    this.examEvents.dismissPopup().subscribe({ error: () => {} });
  }

  protected study(): void {
    this.close();
    this.router.navigate(['/simulados']);
  }

  /** "dom., 08/11/2026" */
  protected formatDate(iso: string): string {
    const [y, m, d] = iso.split('-').map(Number);
    const date = new Date(y, m - 1, d);
    const wd = date.toLocaleDateString('pt-BR', { weekday: 'short' });
    return `${wd} ${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}/${y}`;
  }

  private openChooser(): void {
    this.picked.set(new Set(this.mine().map(e => e.id)));
    this.mode.set('choose');
    this.open.set(true);
  }
}
