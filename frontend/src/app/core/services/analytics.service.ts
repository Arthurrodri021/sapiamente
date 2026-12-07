import { DestroyRef, Injectable, effect, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { ConsentService } from './consent.service';

/** Eventos aceitos pelo backend (catálogo fechado em AnalyticsEventCatalog). */
export type AnalyticsEventName =
  | 'page_view' | 'plans_viewed' | 'paywall_shown' | 'checkout_started' | 'checkout_returned' | 'simulado_exit';

/** Motivos de paywall (limite do Free que apareceu para o aluno). */
export type PaywallReason = 'score_locked' | 'no_coins' | 'no_hearts' | 'trilha_premium';

type Props = Record<string, string | number | boolean>;

interface QueuedEvent { name: AnalyticsEventName; path: string; props?: Props; at: string }

const ANON_KEY = 'sapiamente_aid';
const SESSION_KEY = 'sapiamente_sid';
const FLUSH_MS = 15_000;
const MAX_BATCH = 20;

/**
 * Medição de navegação (Camada 2 da Inteligência do admin): telas vistas, limites do Free, visitas aos
 * planos, ida ao pagamento e saídas do simulado. Só envia com os cookies de medição ACEITOS no banner;
 * rejeitou → nada é coletado e o id anônimo é apagado. Envio em lote (a cada 15 s, ao juntar 20 eventos
 * ou ao sair/ocultar a página). Falhas são silenciosas: medir nunca atrapalha o uso.
 */
@Injectable({ providedIn: 'root' })
export class AnalyticsService {
  private http = inject(HttpClient);
  private router = inject(Router);
  private auth = inject(AuthService);
  private consent = inject(ConsentService);

  private readonly url = `${environment.apiUrl}/events`;
  private queue: QueuedEvent[] = [];
  private timer: ReturnType<typeof setInterval> | null = null;
  private started = false;

  constructor() {
    // Rejeitou depois de aceitar: descarta o que estava na fila e o id anônimo do navegador.
    effect(() => {
      if (this.consent.choice() === 'rejected') {
        this.queue = [];
        this.safe(() => localStorage.removeItem(ANON_KEY));
      }
    });
  }

  /** Liga a medição de telas (chamado uma vez no boot do app). */
  start(destroyRef?: DestroyRef): void {
    if (this.started) return;
    this.started = true;
    const sub = this.router.events.pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe(e => this.track('page_view', undefined, e.urlAfterRedirects));
    const onHide = () => { if (document.visibilityState === 'hidden') this.flush(true); };
    document.addEventListener('visibilitychange', onHide);
    window.addEventListener('pagehide', () => this.flush(true));
    destroyRef?.onDestroy(() => { sub.unsubscribe(); document.removeEventListener('visibilitychange', onHide); });
  }

  /** Registra um evento (ignorado sem consentimento de medição). */
  track(name: AnalyticsEventName, props?: Props, path?: string): void {
    if (!this.consent.measurementAllowed()) return;
    const clean = (path ?? this.router.url).split(/[?#]/)[0] || '/';
    if (clean.startsWith('/admin')) return; // uso interno não entra
    this.queue.push({ name, path: clean, props, at: new Date().toISOString() });
    if (this.queue.length >= MAX_BATCH) {
      this.flush();
    } else if (!this.timer) {
      this.timer = setInterval(() => this.flush(), FLUSH_MS);
    }
  }

  /** Atalho: um limite do Free apareceu para o aluno. */
  paywall(reason: PaywallReason): void {
    this.track('paywall_shown', { reason });
  }

  /**
   * Envia a fila. {@code beforeLeave}: a página vai sumir (redirecionamento ao pagamento, aba oculta)
   * → usa fetch com keepalive, que sobrevive à navegação.
   */
  flush(beforeLeave = false): void {
    if (!this.queue.length) {
      this.stopTimer();
      return;
    }
    if (!this.consent.measurementAllowed()) {
      this.queue = [];
      this.stopTimer();
      return;
    }
    const events = this.queue.splice(0, 50);
    const body = { anonymousId: this.anonymousId(), sessionId: this.sessionId(), events };
    if (!this.queue.length) this.stopTimer();

    if (beforeLeave && typeof fetch === 'function') {
      const token = this.auth.getAccessToken();
      const headers: Record<string, string> = { 'Content-Type': 'application/json' };
      if (token && this.auth.isAuthenticated()) headers['Authorization'] = `Bearer ${token}`;
      fetch(this.url, { method: 'POST', headers, body: JSON.stringify(body), keepalive: true }).catch(() => {});
      return;
    }
    this.http.post(this.url, body).subscribe({ error: () => {} });
  }

  private stopTimer(): void {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = null;
    }
  }

  /** Id aleatório do navegador (liga as visitas antes e depois do cadastro). Só existe com consentimento. */
  private anonymousId(): string | null {
    return this.safe(() => {
      let id = localStorage.getItem(ANON_KEY);
      if (!id) {
        id = crypto.randomUUID();
        localStorage.setItem(ANON_KEY, id);
      }
      return id;
    }) ?? null;
  }

  private sessionId(): string | null {
    return this.safe(() => {
      let id = sessionStorage.getItem(SESSION_KEY);
      if (!id) {
        id = crypto.randomUUID();
        sessionStorage.setItem(SESSION_KEY, id);
      }
      return id;
    }) ?? null;
  }

  private safe<T>(fn: () => T): T | undefined {
    try {
      return fn();
    } catch {
      return undefined; // storage indisponível (modo privado etc.)
    }
  }
}
