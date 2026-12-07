import { Component, computed, inject } from '@angular/core';
import { SessionService } from '../../../core/services/session.service';
import { AuthService } from '../../../core/services/auth.service';

/**
 * Modal de aviso de expiração de sessão (idle-timeout). Aparece {@link SessionService.WARN_BEFORE_MS}
 * antes do encerramento por inatividade, com um cronômetro regressivo. "Continuar conectado" renova a
 * sessão; "Sair" faz logout imediato. Nunca aparece durante um simulado (a sessão fica travada viva).
 * Montado na raiz do app para cobrir qualquer tela autenticada.
 */
@Component({
  selector: 'app-session-warning',
  standalone: true,
  template: `
    @if (session.warning()) {
      <div class="sw-backdrop">
        <div class="sw-modal" role="alertdialog" aria-modal="true" aria-labelledby="sw-title">
          <div class="sw-ico"><span class="material-icons">schedule</span></div>
          <h2 id="sw-title" class="sw-title">Sua sessão vai expirar</h2>
          <p class="sw-text">
            Você está inativo há um tempo. Se não clicar em <b>Continuar conectado</b>,
            sua sessão será encerrada em <b>{{ countdown() }}</b>.
          </p>
          <div class="sw-actions">
            <button type="button" class="sw-btn sw-primary" (click)="session.continueSession()">
              Continuar conectado
            </button>
            <button type="button" class="sw-btn sw-ghost" (click)="logout()">Sair</button>
          </div>
        </div>
      </div>
    }
  `,
  styles: [`
    .sw-backdrop {
      position: fixed; inset: 0; z-index: 9000;
      display: flex; align-items: center; justify-content: center;
      background: rgba(9, 20, 26, 0.55); backdrop-filter: blur(2px);
      padding: 20px;
    }
    .sw-modal {
      width: 100%; max-width: 400px;
      background: var(--surface, #fff); color: var(--text, #16232b);
      border: 1px solid var(--line-2, #e2e8ec); border-radius: var(--r-lg, 20px);
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.28);
      padding: 26px 24px; text-align: center;
      animation: sw-pop 0.18s ease;
    }
    @keyframes sw-pop { from { transform: scale(0.94); opacity: 0; } to { transform: scale(1); opacity: 1; } }
    .sw-ico {
      width: 54px; height: 54px; margin: 0 auto 12px;
      display: flex; align-items: center; justify-content: center;
      border-radius: 999px; background: rgba(21, 181, 166, 0.12);
    }
    .sw-ico .material-icons { font-size: 28px; color: var(--teal, #15B5A6); }
    .sw-title { font-family: var(--display); font-size: 19px; font-weight: 800; margin: 0 0 8px; }
    .sw-text { font-size: 14px; color: var(--text-mid, #5b6b74); line-height: 1.5; margin: 0 0 18px; }
    .sw-text b { color: var(--text, #16232b); font-variant-numeric: tabular-nums; }
    .sw-actions { display: flex; flex-direction: column; gap: 10px; }
    .sw-btn {
      width: 100%; padding: 12px 16px; border-radius: 999px;
      font-size: 14px; font-weight: 700; cursor: pointer; border: 1px solid transparent;
      transition: 0.15s ease;
    }
    .sw-primary { background: var(--lime, #86e01e); color: var(--teal-ink, #0c3b34); box-shadow: var(--sh-lime); }
    .sw-primary:hover { filter: brightness(1.04); }
    .sw-ghost { background: transparent; border-color: var(--line-2, #e2e8ec); color: var(--text-mid, #5b6b74); }
    .sw-ghost:hover { background: var(--surface-2, rgba(0,0,0,0.04)); color: var(--text, #16232b); }
  `],
})
export class SessionWarningComponent {
  protected session = inject(SessionService);
  private auth = inject(AuthService);

  /** Cronômetro mm:ss a partir dos segundos restantes. */
  protected countdown = computed(() => {
    const s = this.session.secondsLeft();
    const mm = String(Math.floor(s / 60)).padStart(2, '0');
    const ss = String(s % 60).padStart(2, '0');
    return `${mm}:${ss}`;
  });

  protected logout(): void {
    this.session.endExam();
    this.auth.logout();
  }
}
