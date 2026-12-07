import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminMessagesService } from '../../admin-messages.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ContactMessage } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

type Tab = 'pendentes' | 'respondidas';

/** Fale Conosco (admin): lista mensagens pendentes/respondidas e responde por e-mail. */
@Component({
  selector: 'app-admin-mensagens',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-mensagens.component.html',
  styleUrl: './admin-mensagens.component.scss',
})
export class AdminMensagensComponent implements OnInit {
  private api = inject(AdminMessagesService);
  private notify = inject(NotificationService);

  protected readonly tab = signal<Tab>('pendentes');
  protected readonly items = signal<ContactMessage[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal(false);

  /** Mensagem com o formulário de resposta aberto. */
  protected readonly openId = signal<string | null>(null);
  protected readonly sending = signal<string | null>(null);
  protected replyText = '';

  ngOnInit(): void {
    this.load();
  }

  protected setTab(t: Tab): void {
    if (this.tab() === t) return;
    this.tab.set(t);
    this.openId.set(null);
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    const status = this.tab() === 'pendentes' ? 'PENDING' : 'ANSWERED';
    this.api.list(status).subscribe({
      next: rows => { this.items.set(rows); this.loading.set(false); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }

  protected toggleReply(m: ContactMessage): void {
    if (this.openId() === m.id) {
      this.openId.set(null);
    } else {
      this.openId.set(m.id);
      this.replyText = '';
    }
  }

  protected isSending(id: string): boolean {
    return this.sending() === id;
  }

  protected send(m: ContactMessage): void {
    if (this.sending()) return;
    const text = this.replyText.trim();
    if (!text) {
      this.notify.error('Escreva a resposta antes de enviar.');
      return;
    }
    this.sending.set(m.id);
    this.api.reply(m.id, text).subscribe({
      next: () => {
        this.notify.success('Resposta enviada por e-mail.');
        this.sending.set(null);
        this.openId.set(null);
        this.replyText = '';
        // Sai da lista de pendentes; o badge é atualizado.
        this.items.update(list => list.filter(x => x.id !== m.id));
        this.api.refreshCount();
      },
      error: err => {
        this.sending.set(null);
        this.notify.error(err?.error?.message ?? 'Falha ao enviar a resposta.');
      },
    });
  }
}
