import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';

/**
 * Integração com o Google AdSense (display). Carrega o script do AdSense uma única vez e só
 * quando há um client id configurado (`environment.adsenseClientId`). Sem client id, o serviço
 * fica em no-op e os slots (`app-ad-slot`) caem no placeholder — é o "AdSense com fallback".
 *
 * O gate por plano (só o plano gratuito vê anúncios) é feito por quem renderiza o slot
 * (`@if (isFreePlan)`), não aqui.
 *
 * Rewarded (anúncio recompensado, ex.: dobrar power-up) NÃO é AdSense — na web é um formato do
 * Google Ad Manager (GPT). Fica para uma fase futura (cenário B); hoje o rewarded é simulado.
 */
@Injectable({ providedIn: 'root' })
export class AdsService {
  private scriptRequested = false;

  /** Client id do publisher ('ca-pub-...'), ou string vazia se não configurado. */
  get clientId(): string {
    return (environment as { adsenseClientId?: string }).adsenseClientId ?? '';
  }

  /** True quando há client id — só então renderizamos anúncios reais (senão, placeholder). */
  get enabled(): boolean {
    return this.clientId.trim().length > 0;
  }

  /**
   * Injeta o script do AdSense no <head> uma única vez (idempotente). No-op quando desabilitado
   * ou fora do browser. Chamado pelos slots ao inicializar.
   */
  loadScript(): void {
    if (!this.enabled || this.scriptRequested) return;
    if (typeof document === 'undefined') return; // guarda p/ SSR/testes sem DOM
    this.scriptRequested = true;

    const src = `https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=${encodeURIComponent(this.clientId)}`;
    if (document.querySelector(`script[src^="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"]`)) {
      return; // já presente (ex.: adicionado por outro slot ou no index.html)
    }
    const s = document.createElement('script');
    s.async = true;
    s.src = src;
    s.crossOrigin = 'anonymous';
    document.head.appendChild(s);
  }

  /** Empurra um slot para a fila de renderização do AdSense. No-op quando desabilitado. */
  push(): void {
    if (!this.enabled || typeof window === 'undefined') return;
    try {
      const w = window as unknown as { adsbygoogle?: unknown[] };
      (w.adsbygoogle = w.adsbygoogle || []).push({});
    } catch {
      // AdSense ainda não carregou / bloqueado por adblock — silencioso (placeholder segue visível).
    }
  }
}
