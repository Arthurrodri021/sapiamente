import { Component, HostBinding, Input, effect, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AdsService } from '../../../core/services/ads.service';
import { AdsConfigService } from '../../../core/services/ads-config.service';

/**
 * Slot de anúncio reutilizável (Google AdSense com fallback a placeholder).
 *
 * - Com `environment.adsenseClientId` + `slot` preenchidos → renderiza o `<ins class="adsbygoogle">`
 *   real e empurra para a fila do AdSense.
 * - Sem client id (ou sem `slot`) → mostra o placeholder (mesmo visual dos slots atuais).
 *
 * - Formato desligado no admin (Admin → Configurações → Anúncios, via `kind`) → não renderiza nada.
 *
 * O componente NÃO decide o gate por plano — quem o renderiza envolve com `@if (isFreePlan)`.
 * Só o plano gratuito vê anúncios; Premium nunca renderiza o slot.
 *
 * Rewarded (anúncio recompensado) não é AdSense e não é tratado aqui (ver AdsService).
 */
@Component({
  selector: 'app-ad-slot',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './ad-slot.component.html',
  styleUrl: './ad-slot.component.scss',
})
export class AdSlotComponent {
  /** data-ad-slot do AdSense (id do bloco criado no painel). Vazio => sempre placeholder. */
  @Input() slot = '';
  /** Rótulo acima do slot (exigido pela política do AdSense: identificar como publicidade). */
  @Input() label = 'Anúncio';
  /** Largura fixa em px (banner). Vazio => responsivo (data-ad-format="auto"). */
  @Input() width?: number;
  /** Altura fixa em px (banner). Vazio => responsivo. */
  @Input() height?: number;
  /** data-ad-format quando responsivo (sem width/height). */
  @Input() format = 'auto';
  /** Slot alto (rail 300×600) — aplica a classe .tall do tema. */
  @Input() tall = false;
  /** Mostra o link "Remover anúncios →" para /planos. */
  @Input() upgradeLink = false;
  /** Texto do placeholder; default derivado do tamanho ("728 × 90") ou "Espaço publicitário". */
  @Input() placeholder?: string;
  /** Formato da posição — cada um tem seu liga-desliga no admin. */
  @Input() kind: 'banner' | 'sidebar' | 'vignette' = 'banner';

  private readonly ads = inject(AdsService);
  private readonly adsConfig = inject(AdsConfigService);
  private pushed = false;

  constructor() {
    // A configuração chega por HTTP depois do primeiro render: empurra o bloco real para o
    // AdSense quando o formato fica ligado (uma única vez por slot).
    effect(() => {
      if (!this.allowed || !this.showReal || this.pushed) return;
      this.pushed = true;
      setTimeout(() => {
        this.ads.loadScript();
        this.ads.push();
      });
    });
  }

  /** Formato ligado no admin (lido de GET /api/ads/config). */
  get allowed(): boolean {
    switch (this.kind) {
      case 'sidebar': return this.adsConfig.sidebar();
      case 'vignette': return this.adsConfig.vignette();
      default: return this.adsConfig.banner();
    }
  }

  /** Formato desligado → o host some (sem deixar margem/caixa vazia no layout). */
  @HostBinding('style.display') get hostDisplay(): string | null {
    return this.allowed ? null : 'none';
  }

  /** True só quando há client id E um slot id — senão cai no placeholder. */
  get showReal(): boolean {
    return this.ads.enabled && this.slot.trim().length > 0;
  }

  get fixed(): boolean {
    return !!(this.width && this.height);
  }

  get clientId(): string {
    return this.ads.clientId;
  }

  get placeholderLabel(): string {
    if (this.placeholder) return this.placeholder;
    if (this.fixed) return `${this.width} × ${this.height}`;
    return 'Espaço publicitário';
  }
}
