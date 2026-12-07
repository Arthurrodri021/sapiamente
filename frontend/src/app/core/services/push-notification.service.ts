import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';

/** Caminho do Service Worker de push (servido de `public/push-sw.js`). */
export const PUSH_SW_PATH = '/push-sw.js';

export type PushPermission = NotificationPermission | 'unsupported';

/** Resultado de {@link PushNotificationService.enable}. */
export type PushEnableResult = 'subscribed' | 'denied' | 'dismissed' | 'unsupported' | 'disabled' | 'error';

interface PublicKeyResponse {
  enabled: boolean;
  publicKey: string;
}

/**
 * Notificações push no navegador (Web Push W3C + VAPID).
 *
 * Fluxo: o usuário clica em "Ativar" → pedimos a permissão (precisa ser dentro do clique) →
 * registramos o Service Worker `push-sw.js` → `pushManager.subscribe` com a chave pública VAPID
 * do backend → enviamos a assinatura para `POST /api/push/subscriptions`.
 *
 * Estado exposto em signals: `supported`, `permission`, `subscribed`, `busy`.
 */
@Injectable({ providedIn: 'root' })
export class PushNotificationService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/push`;

  readonly supported = signal<boolean>(PushNotificationService.isSupported());
  readonly permission = signal<PushPermission>(PushNotificationService.currentPermission());
  readonly subscribed = signal(false);
  readonly busy = signal(false);

  static isSupported(): boolean {
    return typeof window !== 'undefined'
      && typeof navigator !== 'undefined'
      && 'serviceWorker' in navigator
      && 'PushManager' in window
      && 'Notification' in window;
  }

  private static currentPermission(): PushPermission {
    return PushNotificationService.isSupported() ? Notification.permission : 'unsupported';
  }

  /**
   * Lê o estado atual (permissão + assinatura existente). Se o navegador já está assinado,
   * re-sincroniza com o backend (upsert idempotente) — cobre troca de conta no mesmo navegador.
   * Nunca pede permissão.
   */
  async init(): Promise<void> {
    if (!this.supported()) return;
    this.permission.set(Notification.permission);
    try {
      const sub = await this.currentSubscription();
      const active = !!sub && Notification.permission === 'granted';
      this.subscribed.set(active);
      if (active && sub) {
        await firstValueFrom(this.http.post<void>(`${this.base}/subscriptions`, sub.toJSON()));
      }
    } catch {
      // Estado indisponível (ex.: modo privado) — fica como "não assinado".
    }
  }

  /**
   * Ativa as notificações. DEVE ser chamado a partir de um clique do usuário: a permissão é pedida
   * logo no início, antes de qualquer `await`, para não perder a "ativação do usuário" (Safari exige).
   */
  async enable(): Promise<PushEnableResult> {
    if (!this.supported()) return 'unsupported';
    const permissionPromise = Notification.permission === 'granted'
      ? Promise.resolve<NotificationPermission>('granted')
      : Notification.requestPermission();

    this.busy.set(true);
    try {
      const permission = await permissionPromise;
      this.permission.set(permission);
      if (permission === 'denied') return 'denied';
      if (permission !== 'granted') return 'dismissed';

      const key = await firstValueFrom(this.http.get<PublicKeyResponse>(`${this.base}/public-key`));
      if (!key?.enabled || !key.publicKey) return 'disabled';

      await navigator.serviceWorker.register(PUSH_SW_PATH, { scope: '/' });
      const registration = await navigator.serviceWorker.ready;
      const existing = await registration.pushManager.getSubscription();
      const sub = existing ?? await registration.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: urlBase64ToUint8Array(key.publicKey),
      });

      await firstValueFrom(this.http.post<void>(`${this.base}/subscriptions`, sub.toJSON()));
      this.subscribed.set(true);
      return 'subscribed';
    } catch {
      return 'error';
    } finally {
      this.busy.set(false);
    }
  }

  /** Desativa as notificações deste navegador (backend + navegador). */
  async disable(): Promise<void> {
    if (!this.supported()) return;
    this.busy.set(true);
    try {
      const sub = await this.currentSubscription();
      if (sub) {
        try {
          await firstValueFrom(this.http.delete<void>(`${this.base}/subscriptions`, { body: { endpoint: sub.endpoint } }));
        } catch {
          // Backend fora do ar não impede cancelar no navegador; o envio limparia a assinatura no 410.
        }
        await sub.unsubscribe();
      }
      this.subscribed.set(false);
    } finally {
      this.busy.set(false);
    }
  }

  private async currentSubscription(): Promise<PushSubscription | null> {
    const registration = await navigator.serviceWorker.getRegistration('/');
    return registration ? registration.pushManager.getSubscription() : null;
  }
}

/** Converte a chave VAPID (base64url) no formato exigido por `applicationServerKey`. */
export function urlBase64ToUint8Array(base64Url: string): Uint8Array<ArrayBuffer> {
  const padding = '='.repeat((4 - (base64Url.length % 4)) % 4);
  const base64 = (base64Url + padding).replace(/-/g, '+').replace(/_/g, '/');
  const raw = atob(base64);
  const output = new Uint8Array(new ArrayBuffer(raw.length));
  for (let i = 0; i < raw.length; i++) output[i] = raw.charCodeAt(i);
  return output;
}
