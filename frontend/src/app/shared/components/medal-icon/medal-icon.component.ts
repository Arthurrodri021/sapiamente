import { Component, Input } from '@angular/core';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';
import { MEDAL_LOTTIE_CODES } from './medal-codes';

/**
 * Ícone de uma medalha (conquista): animação Lottie própria por `code`
 * (assets/lottie/medals/<code>.json, geradas por scripts/lottie/medals.mjs) ou, para
 * conquistas sem animação, o emoji vindo do backend.
 *
 * Uso: <app-medal-icon [code]="a.code" [icon]="a.icon" [size]="26" [locked]="!a.unlocked" />
 * - `locked` congela no frame de repouso e aplica o cinza (estado bloqueado).
 */
@Component({
  selector: 'app-medal-icon',
  standalone: true,
  imports: [LottieIconComponent],
  template: `
    @if (hasLottie) {
      <app-lottie-icon [src]="'assets/lottie/medals/' + code + '.json'" [size]="size"
                       [playing]="playing && !locked" [grayscale]="locked" />
    } @else {
      <span class="medal-icon-emoji" [class.gray]="locked"
            [style.font-size.px]="size * 0.72" [style.width.px]="size" [style.height.px]="size">{{ icon }}</span>
    }
  `,
  styles: [`
    :host { display: inline-flex; line-height: 0; flex-shrink: 0; }
    .medal-icon-emoji {
      display: inline-flex; align-items: center; justify-content: center; line-height: 1;
      &.gray { filter: grayscale(1) opacity(0.45); }
    }
  `],
})
export class MedalIconComponent {
  @Input() code: string | null | undefined;
  /** Emoji de fallback (achievements.icon). */
  @Input() icon = '🏅';
  @Input() size = 32;
  @Input() locked = false;
  @Input() playing = true;

  get hasLottie(): boolean {
    return !!this.code && MEDAL_LOTTIE_CODES.has(this.code);
  }
}
