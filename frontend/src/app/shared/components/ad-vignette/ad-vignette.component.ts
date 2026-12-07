import { Component, OnDestroy, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { VignetteService } from '../../../core/services/vignette.service';
import { AdsConfigService } from '../../../core/services/ads-config.service';
import { AdSlotComponent } from '../ad-slot/ad-slot.component';
import { AD_SLOTS } from '../../../core/config/ad-slots';

/**
 * Vinheta de anúncio (tela cheia) — desenha o pedido atual do VignetteService. Montada uma vez na
 * raiz (`app.ts`). O botão de fechar só libera após `vignetteSkipSeconds` (configurável no admin).
 *
 * Hoje o conteúdo é um bloco display do AdSense (placeholder enquanto o id estiver vazio). Para a
 * vinheta "oficial" do Google (Auto Ads → vinheta, ou Ad Manager interstitial), basta trocar o
 * miolo deste componente — os pontos de chamada (`VignetteService.show`) continuam os mesmos.
 */
@Component({
  selector: 'app-ad-vignette',
  standalone: true,
  imports: [AdSlotComponent, RouterLink],
  template: `
    @if (vignette.current()) {
      <div class="vg-overlay" role="dialog" aria-modal="true" aria-label="Anúncio">
        <div class="vg-card">
          <div class="vg-top">
            <span class="vg-tag">Anúncio</span>
            @if (remaining() > 0) {
              <span class="vg-count">Você pode continuar em {{ remaining() }}s</span>
            } @else {
              <button type="button" class="vg-close" (click)="close()" aria-label="Fechar anúncio">✕</button>
            }
          </div>
          <div class="vg-ad">
            <app-ad-slot kind="vignette" [slot]="slotId" [width]="336" [height]="280" label=""></app-ad-slot>
          </div>
          <div class="vg-actions">
            <button type="button" class="btn-lime" [disabled]="remaining() > 0" (click)="close()">
              {{ remaining() > 0 ? 'Aguarde…' : 'Continuar →' }}
            </button>
            <a routerLink="/planos" [queryParams]="{ from: 'ads' }" class="vg-remove" (click)="vignette.close(false)">Remover anúncios com o Premium</a>
          </div>
        </div>
      </div>
    }
  `,
  styles: [`
    .vg-overlay {
      position: fixed; inset: 0; z-index: 1000;
      background: var(--shadow-dark); backdrop-filter: blur(4px);
      display: flex; align-items: center; justify-content: center; padding: 16px;
    }
    .vg-card {
      background: var(--surface); border: 1px solid var(--line);
      border-radius: var(--r-lg); box-shadow: var(--sh-pop);
      padding: 18px; width: 100%; max-width: 400px;
      display: flex; flex-direction: column; gap: 14px;
    }
    .vg-top { display: flex; align-items: center; justify-content: space-between; min-height: 28px; }
    .vg-tag {
      font-size: 11px; font-weight: 800; letter-spacing: .6px; text-transform: uppercase;
      color: var(--text-dim);
    }
    .vg-count { font-size: 12px; font-weight: 600; color: var(--text-mid); }
    .vg-close {
      width: 28px; height: 28px; border-radius: 999px; border: 1px solid var(--line);
      background: var(--surface-2); color: var(--text-mid); cursor: pointer; font-size: 13px;
    }
    .vg-ad { display: flex; justify-content: center; overflow: hidden; max-width: 100%; }
    .vg-actions { display: flex; flex-direction: column; align-items: center; gap: 10px; }
    .vg-actions .btn-lime { width: 100%; }
    .vg-remove { font-size: 12px; font-weight: 700; color: var(--teal-deep); text-decoration: none; }
    .vg-remove:hover { text-decoration: underline; }
  `],
})
export class AdVignetteComponent implements OnDestroy {
  protected vignette = inject(VignetteService);
  private adsConfig = inject(AdsConfigService);

  protected readonly slotId = AD_SLOTS.vinheta;
  protected readonly remaining = signal(0);
  private timer?: ReturnType<typeof setInterval>;

  constructor() {
    // A cada nova vinheta, reinicia a contagem até liberar o "Continuar".
    effect(() => {
      const req = this.vignette.current();
      this.stopTimer();
      if (!req) return;
      this.remaining.set(this.adsConfig.vignetteSkipSeconds());
      this.timer = setInterval(() => {
        const left = this.remaining() - 1;
        this.remaining.set(Math.max(0, left));
        if (left <= 0) this.stopTimer();
      }, 1000);
    });
  }

  protected close(): void {
    if (this.remaining() > 0) return;
    this.vignette.close();
  }

  private stopTimer(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  ngOnDestroy(): void {
    this.stopTimer();
  }
}
