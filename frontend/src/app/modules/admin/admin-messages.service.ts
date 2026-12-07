import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ContactMessage } from './admin.models';

/**
 * Cliente HTTP da Área do Administrador — Fale Conosco (/api/admin/contact-messages).
 * Exige role ADMIN. Mantém `count` (signal) para o badge de pendentes na sidebar.
 */
@Injectable({ providedIn: 'root' })
export class AdminMessagesService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/contact-messages`;

  /** Mensagens pendentes (badge da sidebar). */
  readonly count = signal(0);

  /** GET lista (opcionalmente por status PENDING|ANSWERED). */
  list(status?: 'PENDING' | 'ANSWERED'): Observable<ContactMessage[]> {
    const params = status ? { status } : undefined;
    return this.http.get<ContactMessage[]>(this.base, { params });
  }

  /** POST responde uma mensagem (o backend envia o e-mail ao remetente). */
  reply(id: string, reply: string): Observable<ContactMessage> {
    return this.http.post<ContactMessage>(`${this.base}/${encodeURIComponent(id)}/reply`, { reply });
  }

  /** Recarrega só o contador do badge (pendentes). */
  refreshCount(): void {
    this.http.get<{ pending: number }>(`${this.base}/count`).pipe(
      tap(r => this.count.set(r.pending)),
    ).subscribe({ error: () => {} });
  }
}
