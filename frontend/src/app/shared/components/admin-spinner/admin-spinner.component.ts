import { Component, Input } from '@angular/core';

/**
 * Loader da área de administração — círculo girando + texto "Aguarde".
 *
 * Visual sóbrio e neutro (anel teal do sistema), diferente do mascote usado nas
 * telas do aluno. Respeita `prefers-reduced-motion` (o anel só pulsa, sem girar).
 *
 * Uso: <app-admin-spinner />  ou  <app-admin-spinner label="Aguarde…" />
 */
@Component({
  selector: 'app-admin-spinner',
  standalone: true,
  template: `
    <div class="as-wrap" role="status" aria-live="polite">
      <span class="as-ring" aria-hidden="true"></span>
      @if (label) {
        <span class="as-label">{{ label }}</span>
      }
    </div>
  `,
  styles: [`
    :host { display: block; }
    .as-wrap {
      display: flex; flex-direction: column; align-items: center; justify-content: center;
      gap: 12px; padding: 36px 16px; text-align: center;
    }
    .as-ring {
      width: 40px; height: 40px; border-radius: 50%;
      border: 3.5px solid color-mix(in srgb, var(--teal, #0FB7A6) 22%, transparent);
      border-top-color: var(--teal, #0FB7A6);
      animation: as-spin 0.75s linear infinite;
    }
    .as-label {
      font-weight: 800; font-size: 13.5px; letter-spacing: 0.3px;
      color: var(--text-mid, #4C615B);
    }
    @keyframes as-spin { to { transform: rotate(360deg); } }
    @media (prefers-reduced-motion: reduce) {
      .as-ring { animation: as-pulse 1.2s ease-in-out infinite; }
    }
    @keyframes as-pulse {
      0%, 100% { opacity: 1;   transform: scale(1); }
      50%      { opacity: 0.5; transform: scale(0.92); }
    }
  `],
})
export class AdminSpinnerComponent {
  /** Texto ao lado/abaixo do círculo. */
  @Input() label = 'Aguarde';
}
