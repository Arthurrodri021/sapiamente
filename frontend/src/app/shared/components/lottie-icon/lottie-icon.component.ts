import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  OnChanges,
  OnDestroy,
  PLATFORM_ID,
  SimpleChanges,
  ViewChild,
  inject,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import type { AnimationItem } from 'lottie-web';

/**
 * Ícone animado via Lottie (player SVG leve, carregado sob demanda).
 *
 * Uso: <app-lottie-icon src="assets/lottie/coin.json" [size]="20" />
 * - `playing=false` congela no primeiro frame (ex.: medalha bloqueada).
 * - `grayscale` aplica filtro de dessaturação (estado bloqueado).
 * - `respectReducedMotion=false` mantém a animação mesmo sob
 *   `prefers-reduced-motion` (uso em elementos decorativos de destaque, como o
 *   anel da trilha, para que a trilha anime de forma consistente).
 */
@Component({
  selector: 'app-lottie-icon',
  standalone: true,
  template: `<div #host class="lottie-host" [class.gray]="grayscale"
                  [style.width.px]="size" [style.height.px]="size"></div>`,
  styles: [`
    :host { display: inline-flex; line-height: 0; }
    .lottie-host { display: inline-block; }
    .lottie-host.gray { filter: grayscale(1) opacity(0.45); }
  `],
})
export class LottieIconComponent implements AfterViewInit, OnChanges, OnDestroy {
  @ViewChild('host', { static: true }) host!: ElementRef<HTMLDivElement>;

  @Input({ required: true }) src!: string;
  @Input() size = 32;
  @Input() loop = true;
  @Input() playing = true;
  @Input() grayscale = false;
  @Input() respectReducedMotion = true;
  /**
   * Quadro "de descanso" mostrado quando a animação está parada (playing=false) ou com
   * prefers-reduced-motion. Sem ele: quadro 0 quando parada, último quadro no reduced-motion.
   * Útil quando esses quadros não mostram o desenho completo (ex.: dardo ainda fora do alvo).
   */
  @Input() restFrame?: number;

  private anim?: AnimationItem;
  private destroyed = false;
  // SSG/AdSense: lottie-web toca window/document/matchMedia — só roda no browser (no prerender fica inerte).
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  ngAfterViewInit(): void {
    this.load();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['src'] && !changes['src'].firstChange) {
      this.load();
      return;
    }
    if (changes['playing'] && !changes['playing'].firstChange && this.anim) {
      this.playing ? this.anim.play() : this.anim.goToAndStop(this.restFrame ?? 0, true);
    }
  }

  private async load(): Promise<void> {
    if (!this.isBrowser) return; // prerender/SSG: sem DOM de browser, não carrega o player
    // Player "light" (somente SVG, sem expressions) num chunk separado.
    const lottie = (await import('lottie-web/build/player/lottie_light')).default;
    if (this.destroyed) return;

    // Acessibilidade: com prefers-reduced-motion, renderiza o frame final estático.
    // (Ignorado quando respectReducedMotion=false — ex.: anel/faíscas da trilha.)
    const reducedMotion = this.respectReducedMotion
      && typeof matchMedia === 'function'
      && matchMedia('(prefers-reduced-motion: reduce)').matches;

    this.anim?.destroy();
    this.anim = lottie.loadAnimation({
      container: this.host.nativeElement,
      renderer: 'svg',
      loop: this.loop,
      autoplay: this.playing && !reducedMotion,
      path: this.src,
    });
    if (reducedMotion) {
      this.anim.addEventListener('DOMLoaded', () =>
        this.anim?.goToAndStop(this.restFrame ?? Math.max(0, this.anim.totalFrames - 1), true));
    } else if (!this.playing) {
      this.anim.addEventListener('DOMLoaded', () => this.anim?.goToAndStop(this.restFrame ?? 0, true));
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.anim?.destroy();
  }
}
