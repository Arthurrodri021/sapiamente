import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RewardCalendar, RewardClaim } from '../models/reward.model';

/**
 * Calendário de recompensas por login (PD-4). Guarda o estado do calendário e o controle do modal
 * (aberto/coletável), compartilhado entre o modal (no MainLayout) e o chip 🎁 do header.
 */
@Injectable({ providedIn: 'root' })
export class RewardService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/rewards`;

  readonly calendar = signal<RewardCalendar | null>(null);
  readonly open = signal(false);
  readonly claimable = computed(() => this.calendar()?.claimableToday ?? false);
  readonly voucherBalance = computed(() => this.calendar()?.voucherBalance ?? 0);

  /**
   * SÓ FORA DE PRODUÇÃO: `?rewardDate=AAAA-MM-DD` na URL abre o calendário como se hoje fosse essa
   * data (endpoints `/api/dev/rewards`, que só existem no perfil dev do backend). Serve para testar
   * a animação de cada prêmio — ex.: uma quarta (ícone), quinta (power-up) ou domingo (simulado).
   */
  private devDate(): string | null {
    if (environment.production) return null;
    const d = new URLSearchParams(window.location.search).get('rewardDate');
    return d && /^\d{4}-\d{2}-\d{2}$/.test(d) ? d : null;
  }

  private url(action: 'calendar' | 'claim'): string {
    const date = this.devDate();
    return date
      ? `${environment.apiUrl}/dev/rewards/${action}?date=${date}`
      : `${this.base}/${action}`;
  }

  /** Carrega o calendário; abre o modal automaticamente se houver prêmio a coletar hoje. */
  load(autoOpen = true): void {
    this.http.get<RewardCalendar>(this.url('calendar')).subscribe({
      next: c => { this.calendar.set(c); if (autoOpen && c.claimableToday) this.open.set(true); },
      error: () => { /* silencioso — não bloqueia o app */ },
    });
  }

  claim(): Observable<RewardClaim> {
    return this.http.post<RewardClaim>(this.url('claim'), {});
  }

  setCalendar(c: RewardCalendar): void { this.calendar.set(c); }
  /** Abre o modal; carrega o calendário se ainda não veio (o modal só renderiza quando há dados). */
  openModal(): void {
    if (!this.calendar()) { this.load(false); }
    this.open.set(true);
  }
  closeModal(): void { this.open.set(false); }
}
