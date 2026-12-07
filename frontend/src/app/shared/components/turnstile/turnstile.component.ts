import { AfterViewInit, Component, ElementRef, EventEmitter, NgZone, OnDestroy, Output, ViewChild, inject } from '@angular/core';
import { environment } from '../../../../environments/environment';

// A API do Turnstile é injetada no window pelo script da Cloudflare.
declare global {
  interface Window {
    turnstile?: {
      render: (el: HTMLElement, opts: Record<string, unknown>) => string;
      reset: (id: string) => void;
      remove: (id: string) => void;
    };
  }
}

/**
 * Widget do Cloudflare Turnstile (anti-bot). Emite o token via (verified).
 *
 * - Sem site key no environment => não renderiza nada e não bloqueia (backend fica no-op).
 * - O token é de uso único: em erro do formulário, chame reset() para obter um novo.
 * - O script da Cloudflare é carregado uma única vez (compartilhado entre instâncias).
 */
@Component({
  selector: 'app-turnstile',
  standalone: true,
  template: `<div #host class="turnstile-host"></div>`,
  styles: [`.turnstile-host { min-height: 0; margin: 4px 0; }`],
})
export class TurnstileComponent implements AfterViewInit, OnDestroy {
  @ViewChild('host', { static: true }) host!: ElementRef<HTMLDivElement>;
  @Output() verified = new EventEmitter<string>();

  private zone = inject(NgZone);
  private widgetId: string | null = null;
  private static scriptLoading?: Promise<void>;

  get siteKey(): string {
    return environment.turnstileSiteKey;
  }

  ngAfterViewInit(): void {
    if (!this.siteKey) {
      return; // Turnstile desativado neste ambiente
    }
    TurnstileComponent.loadScript()
      .then(() => this.render())
      .catch(() => { /* offline/CSP: silencioso — backend + rate limit seguem protegendo */ });
  }

  private render(): void {
    const ts = window.turnstile;
    if (!ts || !this.host) {
      return;
    }
    this.widgetId = ts.render(this.host.nativeElement, {
      sitekey: this.siteKey,
      callback: (token: string) => this.zone.run(() => this.verified.emit(token)),
      'expired-callback': () => this.zone.run(() => this.verified.emit('')),
      'error-callback': () => this.zone.run(() => this.verified.emit('')),
    });
  }

  /** Reseta o widget para gerar um novo token (o anterior é consumido a cada verificação). */
  reset(): void {
    if (this.widgetId != null && window.turnstile) {
      window.turnstile.reset(this.widgetId);
      this.verified.emit('');
    }
  }

  ngOnDestroy(): void {
    if (this.widgetId != null && window.turnstile) {
      try {
        window.turnstile.remove(this.widgetId);
      } catch {
        /* já removido */
      }
    }
  }

  private static loadScript(): Promise<void> {
    if (window.turnstile) {
      return Promise.resolve();
    }
    if (!TurnstileComponent.scriptLoading) {
      TurnstileComponent.scriptLoading = new Promise<void>((resolve, reject) => {
        const s = document.createElement('script');
        s.src = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';
        s.async = true;
        s.defer = true;
        s.onload = () => resolve();
        s.onerror = () => reject(new Error('turnstile script load failed'));
        document.head.appendChild(s);
      });
    }
    return TurnstileComponent.scriptLoading;
  }
}
