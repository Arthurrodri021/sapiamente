import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Input,
  NgZone,
  OnChanges,
  OnDestroy,
  PLATFORM_ID,
  SimpleChanges,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import type { AnimationItem } from 'lottie-web';

/** Animação de cada emoji (código Unicode → arquivo Lottie + caractere de fallback). */
interface EmojiAsset {
  src: string;
  char: string;
  /** Imagem estática mostrada se o JSON não carregar (antes do caractere). */
  fallbackSrc?: string;
  /** Quadro mostrado parado (reduced-motion). Ausente = último quadro (convenção dos Lotties do projeto). */
  restFrame?: number;
  /** Algumas animações são "de evento" (ex.: coração partido) e não devem repetir. */
  loop?: boolean;
}

const BASE = 'assets/lottie/';

/**
 * Mapa dos emojis usados nas páginas públicas. Prioriza as animações autorais do projeto
 * (assets/lottie); as que não existem vêm do Noto Animated Emoji (CC BY 4.0), copiadas para
 * assets/lottie/noto — nunca do CDN do Google em produção.
 */
const EMOJIS: Record<string, EmojiAsset> = {
  '1f525': { src: BASE + 'flame.json', char: '🔥' },
  // Corações: Noto Animated Emoji (❤️ 2764_fe0f e 💔 1f494). O partido racha no quadro ~20, fica em
  // dois no 40, despedaça entre 60–120 e se recompõe (140–197) — por isso o quadro parado é o 40.
  '2764_fe0f': { src: BASE + 'red-heart.json', char: '❤️', fallbackSrc: BASE + 'red-heart.webp', restFrame: 0 },
  '1f31f': { src: BASE + 'star.json', char: '🌟' },
  '1f389': { src: BASE + 'confetti.json', char: '🎉' },
  '1f494': { src: BASE + 'broken-heart.json', char: '💔', fallbackSrc: BASE + 'broken-heart.webp', restFrame: 40 },
  '1f3c6': { src: BASE + 'trophy.json', char: '🏆' },
  '1f3af': { src: BASE + 'dart.json', char: '🎯', restFrame: 60 },
  '23f0': { src: BASE + 'clock.json', char: '⏰' },
  '1f929': { src: BASE + 'noto/1f929.json', char: '🤩', restFrame: 0 },
  '1f381': { src: BASE + 'gift.json', char: '🎁' },
  '1fa99': { src: BASE + 'coin.json', char: '🪙' },
  '1f60e': { src: BASE + 'noto/1f60e.json', char: '😎', restFrame: 0 },
  '1f4ac': { src: BASE + 'mail.json', char: '💬' },
};

/**
 * Emoji animado decorativo (Lottie, renderer SVG).
 *
 * Uso: <app-animated-emoji code="1f525" [size]="46" />  ou  size="0.95em" (inline em texto),
 *   ou por arquivo: <app-animated-emoji src="assets/lottie/x.json" fallbackSrc="assets/lottie/x.webp" [size]="46" />.
 * - Carrega só quando entra na tela (IntersectionObserver) e destrói a instância ao sair do DOM.
 * - prefers-reduced-motion (ou [playing]="false"): mostra um quadro parado (`restFrame`).
 * - [segment]="[0, 110]": toca só esse trecho, uma vez, e fica no último quadro (ex.: coração se partindo).
 * - Se o JSON falhar, mostra `fallbackSrc` (imagem estática) ou, sem ela, o caractere do emoji.
 * - Sempre aria-hidden: o texto ao redor carrega o significado.
 */
@Component({
  selector: 'app-animated-emoji',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true' },
  template: `
    <span #host class="ae-host" [style.width]="dim" [style.height]="dim">
      @if (failed()) {
        @if (asset?.fallbackSrc; as img) {
          <img class="ae-img" [src]="img" alt="" [style.width]="dim" [style.height]="dim" />
        } @else {
          <span class="ae-char" [style.fontSize]="dim">{{ fallback || asset?.char || '' }}</span>
        }
      }
    </span>`,
  styles: [`
    :host { display: inline-flex; line-height: 0; vertical-align: middle; }
    .ae-host { display: inline-flex; align-items: center; justify-content: center; }
    .ae-char { line-height: 1; font-size: inherit; }
    .ae-img { display: block; object-fit: contain; }
  `],
})
export class AnimatedEmojiComponent implements AfterViewInit, OnChanges, OnDestroy {
  @ViewChild('host', { static: true }) host!: ElementRef<HTMLSpanElement>;

  /** Código Unicode do emoji, no formato do Noto (ex.: '1f525', '2764_fe0f'). Use `code` OU `src`. */
  @Input() code?: string;
  /** Caminho de um JSON Lottie específico (tem precedência sobre `code`). */
  @Input() src?: string;
  /** Imagem estática de reserva quando o JSON de `src` não carrega. */
  @Input() fallbackSrc?: string;
  /** Número = px; string = qualquer unidade CSS (ex.: '0.95em'). */
  @Input() size: number | string = 32;
  /** Caractere mostrado se a animação não carregar. */
  @Input() fallback?: string;
  /** Repetir a animação (padrão: true, exceto emojis "de evento"). */
  @Input() loop?: boolean;
  /** false = fica parado em `restFrame` (ex.: ícone fixo numa fileira). */
  @Input() playing = true;
  /** Quadro mostrado parado (sobrescreve o padrão do emoji). */
  @Input() restFrame?: number;
  /** Toca só o trecho [início, fim] uma vez e para no último quadro. */
  @Input() segment?: [number, number];

  protected readonly failed = signal(false);
  private readonly zone = inject(NgZone);
  /** No prerender (SSR) não há DOM real nem lottie: o emoji só anima no navegador. */
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private anim?: AnimationItem;
  private observer?: IntersectionObserver;
  private destroyed = false;

  get asset(): EmojiAsset | undefined {
    if (this.src) {
      return { src: this.src, char: this.fallback ?? '', fallbackSrc: this.fallbackSrc };
    }
    return this.code ? EMOJIS[this.code] : undefined;
  }

  get dim(): string {
    return typeof this.size === 'number' ? `${this.size}px` : this.size;
  }

  ngAfterViewInit(): void {
    this.scheduleLoad();
  }

  ngOnChanges(changes: SimpleChanges): void {
    const changed = changes['code'] ?? changes['src'] ?? changes['playing'] ?? changes['segment'];
    if (changed && !changed.firstChange) {
      this.scheduleLoad();
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.observer?.disconnect();
    this.anim?.destroy();
  }

  /** Só carrega quando o emoji fica visível (ou de imediato, sem IntersectionObserver). */
  private scheduleLoad(): void {
    if (!this.isBrowser) return;
    this.observer?.disconnect();
    if (!this.asset) {
      this.failed.set(true);
      return;
    }
    if (typeof IntersectionObserver === 'undefined') {
      void this.load();
      return;
    }
    this.zone.runOutsideAngular(() => {
      this.observer = new IntersectionObserver(entries => {
        if (entries.some(e => e.isIntersecting)) {
          this.observer?.disconnect();
          void this.load();
        }
      }, { rootMargin: '200px' });
      this.observer.observe(this.host.nativeElement);
    });
  }

  private async load(): Promise<void> {
    const asset = this.asset;
    if (!asset) return;
    let lottie;
    let data: unknown;
    try {
      // Player "light" (só SVG, sem expressions) num chunk separado — o mesmo do LottieIconComponent.
      // O JSON é baixado aqui (e não via `path`): o lottie-web trata falha de rede como sucesso
      // vazio e não dispara `data_failed`, então o fallback nunca apareceria.
      const [mod, res] = await Promise.all([
        import('lottie-web/build/player/lottie_light'),
        fetch(asset.src),
      ]);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      data = await res.json();
      lottie = mod.default;
    } catch {
      this.fail();
      return;
    }
    if (this.destroyed) return;

    const reducedMotion = typeof matchMedia === 'function'
      && matchMedia('(prefers-reduced-motion: reduce)').matches;

    this.zone.runOutsideAngular(() => {
      this.anim?.destroy();
      this.failed.set(false);
      try {
        const still = reducedMotion || !this.playing;
        const segment = this.segment;
        const anim = lottie.loadAnimation({
          container: this.host.nativeElement,
          renderer: 'svg',
          loop: segment ? false : (this.loop ?? asset.loop ?? true),
          autoplay: !still && !segment,
          animationData: data,
        });
        this.anim = anim;
        anim.addEventListener('data_failed', () => this.fail());
        if (still) {
          anim.addEventListener('DOMLoaded', () => anim.goToAndStop(
            this.restFrame ?? asset.restFrame ?? segment?.[1] ?? Math.max(0, anim.totalFrames - 1), true));
        } else if (segment) {
          anim.addEventListener('DOMLoaded', () => anim.playSegments(segment, true));
        }
      } catch {
        this.fail();
      }
    });
  }

  /** Descarta a animação e mostra a imagem/caractere de reserva. */
  private fail(): void {
    this.anim?.destroy();
    this.anim = undefined;
    if (this.destroyed) return;
    this.zone.run(() => this.failed.set(true));
  }
}
