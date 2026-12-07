import { Component, Input } from '@angular/core';

/**
 * Loader do aluno — o mascote (sapo) "dançando" enquanto algo carrega.
 *
 * Usa o PNG da marca com uma animação de dança em CSS (pulo + gingado + squash),
 * respeitando as cores do sistema. Sob `prefers-reduced-motion` a dança para e
 * fica só o balanço suave da sombra.
 *
 * Uso: <app-mascot-loader />  ou  <app-mascot-loader label="Carregando simulados…" [size]="120" />
 */
@Component({
  selector: 'app-mascot-loader',
  standalone: true,
  template: `
    <div class="ml-wrap" role="status" aria-live="polite">
      <div class="ml-stage" [style.width.px]="size" [style.height.px]="size">
        <img class="ml-sapo"
             src="assets/mascote/projeto-answer-sapo-gamificacao-512.png"
             alt="" aria-hidden="true" [style.width.px]="size" />
        <span class="ml-shadow"></span>
      </div>
      @if (label) {
        <p class="ml-label">{{ label }}</p>
      }
    </div>
  `,
  styles: [`
    :host { display: block; }
    .ml-wrap {
      display: flex; flex-direction: column; align-items: center; justify-content: center;
      gap: 14px; padding: 28px 16px; text-align: center;
    }
    .ml-stage {
      position: relative; display: flex; align-items: flex-end; justify-content: center;
    }
    .ml-sapo {
      display: block; height: auto; transform-origin: 50% 90%;
      animation: ml-dance 1.15s ease-in-out infinite;
      filter: drop-shadow(0 8px 14px rgba(6, 36, 33, 0.18));
    }
    .ml-shadow {
      position: absolute; bottom: -6px; left: 50%; width: 62%; height: 12px;
      transform: translateX(-50%); border-radius: 50%;
      background: radial-gradient(closest-side, rgba(6, 36, 33, 0.28), transparent 75%);
      animation: ml-shadow 1.15s ease-in-out infinite;
    }
    .ml-label {
      margin: 0; font-weight: 800; font-size: 14.5px; letter-spacing: 0.2px;
      color: var(--teal-deep, #0A8C7E);
    }
    @keyframes ml-dance {
      0%   { transform: translateY(0)     rotate(-5deg) scale(1, 1); }
      20%  { transform: translateY(-14px) rotate(5deg)  scale(0.97, 1.03); }
      40%  { transform: translateY(0)     rotate(-4deg) scale(1.04, 0.96); }
      60%  { transform: translateY(-9px)  rotate(6deg)  scale(0.98, 1.02); }
      80%  { transform: translateY(0)     rotate(-5deg) scale(1.03, 0.97); }
      100% { transform: translateY(0)     rotate(-5deg) scale(1, 1); }
    }
    @keyframes ml-shadow {
      0%, 40%, 80%, 100% { transform: translateX(-50%) scale(1);    opacity: 0.85; }
      20%, 60%           { transform: translateX(-50%) scale(0.72); opacity: 0.5; }
    }
    @media (prefers-reduced-motion: reduce) {
      .ml-sapo { animation: ml-breathe 2.4s ease-in-out infinite; }
      .ml-shadow { animation: none; }
    }
    @keyframes ml-breathe {
      0%, 100% { transform: translateY(0) scale(1); }
      50%      { transform: translateY(-4px) scale(1.02); }
    }
  `],
})
export class MascotLoaderComponent {
  /** Texto abaixo do mascote. Passe '' (vazio) para esconder o texto. */
  @Input() label = 'Carregando…';
  /** Largura/altura do palco do mascote, em px. */
  @Input() size = 110;
}
