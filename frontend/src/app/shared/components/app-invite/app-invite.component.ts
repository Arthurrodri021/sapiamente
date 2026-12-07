import { Component, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { NavigationEnd, Router } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { ConsentService } from '../../../core/services/consent.service';

/** Pacote do app Android e loja (o app só existe para Android por enquanto). */
export const ANDROID_PACKAGE = 'com.sapiamente.sapiamente_app';
export const PLAY_STORE_URL = `https://play.google.com/store/apps/details?id=${ANDROID_PACKAGE}`;

const DISMISS_KEY = 'app_invite_dismissed_at';
/** Depois de "Agora não", só volta a convidar após alguns dias. */
const DISMISS_DAYS = 7;
/** Telas onde o convite atrapalharia (prova em andamento, admin). */
const HIDDEN_ROUTES = [/^\/simulados\/execucao\//, /^\/admin(\/|$)/];

/**
 * Monta o link `intent://` do Chrome no Android: abre o app se estiver instalado; senão o Chrome
 * vai direto para a Play Store (fallback). `package=` garante que só o app do Sapiamente recebe
 * o link (e o código de uso único, quando houver).
 */
export function buildAppIntentUrl(code?: string | null): string {
  const query = code ? `?code=${encodeURIComponent(code)}` : '';
  return `intent://open${query}#Intent;scheme=sapiamente;package=${ANDROID_PACKAGE};`
    + `S.browser_fallback_url=${encodeURIComponent(PLAY_STORE_URL)};end`;
}

/** Navegador de celular Android (onde o app existe). Fora do iPhone/desktop. */
export function isAndroidBrowser(ua: string): boolean {
  return /Android/i.test(ua) && !/; wv\)/i.test(ua); // "; wv)" = WebView embutida em outro app
}

/**
 * Convite para usar o app quando o site é aberto no navegador do celular (item 5).
 * "Abrir no app": com login, pede ao backend um código de uso único (2 min) e abre o app com ele
 * — o app troca o código pela sessão (nenhum token vai na URL). Sem app instalado, o próprio
 * Chrome leva à Play Store.
 */
@Component({
  selector: 'app-app-invite',
  standalone: true,
  templateUrl: './app-invite.component.html',
  styleUrl: './app-invite.component.scss',
})
export class AppInviteComponent {
  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private consent = inject(ConsentService);
  private router = inject(Router);

  private readonly url = toSignal(
    this.router.events.pipe(filter(e => e instanceof NavigationEnd), map(e => (e as NavigationEnd).urlAfterRedirects)),
    { initialValue: this.router.url },
  );

  private readonly dismissed = signal(this.readDismissed());
  protected readonly opening = signal(false);

  /** Mostra só no Android, depois do banner de cookies e fora de telas sensíveis. */
  protected readonly visible = computed(() =>
    isAndroidBrowser(navigator.userAgent)
    && this.consent.decided()
    && !this.dismissed()
    && !HIDDEN_ROUTES.some(r => r.test(this.url() ?? '')),
  );

  protected openApp(): void {
    if (this.opening()) return;
    this.opening.set(true);
    if (!this.auth.isAuthenticated()) {
      this.go(null);
      return;
    }
    this.http.post<{ code: string }>(`${environment.apiUrl}/users/me/app-handoff`, {}).subscribe({
      next: r => this.go(r.code),
      // Sem código o app abre normalmente na tela de login — melhor que travar o convite.
      error: () => this.go(null),
    });
  }

  protected notNow(): void {
    try { localStorage.setItem(DISMISS_KEY, String(Date.now())); } catch { /* modo privado */ }
    this.dismissed.set(true);
  }

  private go(code: string | null): void {
    this.opening.set(false);
    // Some até a próxima visita; quem volta ao site depois de abrir o app não é reconvidado logo.
    this.notNow();
    window.location.href = buildAppIntentUrl(code);
  }

  private readDismissed(): boolean {
    try {
      const at = Number(localStorage.getItem(DISMISS_KEY) ?? 0);
      return at > 0 && Date.now() - at < DISMISS_DAYS * 24 * 60 * 60 * 1000;
    } catch {
      return false;
    }
  }
}
