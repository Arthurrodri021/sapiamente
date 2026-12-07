import { Injectable, effect, inject, signal } from '@angular/core';
import { AuthService } from './auth.service';

/**
 * Gerência da sessão do usuário (aviso de expiração + manter viva).
 *
 * Modelo: *idle-timeout com aviso*.
 * - Enquanto o usuário interage (clique/teclado/mouse/scroll/toque), a sessão é considerada
 *   ativa e o access token é renovado silenciosamente antes de expirar — o usuário não perde
 *   a sessão "do nada" (isso, somado ao refresh single-flight do AuthService, elimina os
 *   logouts espúrios que aconteciam com refresh concorrente).
 * - Após {@link IDLE_LIMIT_MS} de inatividade, um modal avisa {@link WARN_BEFORE_MS} antes de
 *   encerrar ("Continuar conectado?" / "Sair"). Qualquer atividade cancela o aviso.
 * - Durante um simulado ({@link beginExam}), a sessão nunca cai por inatividade nem exibe
 *   aviso: só encerra quando o aluno clica em Finalizar ou Pausar ({@link endExam}).
 *
 * O modal é o {@link SessionWarningComponent}, montado na raiz do app; ele lê os signals
 * {@link warning} e {@link secondsLeft} e chama {@link continueSession}/logout.
 */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private auth = inject(AuthService);

  /** Inatividade máxima antes de encerrar a sessão (20 min ociosos + 1 min do aviso). */
  private readonly IDLE_LIMIT_MS = 21 * 60 * 1000; // 21 min
  /** Antecedência do aviso antes do encerramento: aparece aos 20 min de ociosidade, com 1 min p/ clicar. */
  private readonly WARN_BEFORE_MS = 1 * 60 * 1000; // 1 min
  /** Renova o access token quando faltar menos que isto para expirar. */
  private readonly REFRESH_SKEW_MS = 90 * 1000; // 90 s
  /** Período de verificação (1 s p/ o cronômetro do modal descer suave). */
  private readonly TICK_MS = 1000;

  /** True quando o modal de expiração deve aparecer. */
  readonly warning = signal(false);
  /** Segundos restantes até o logout (para o cronômetro do modal). */
  readonly secondsLeft = signal(0);

  /** Simulado em andamento: a sessão fica travada viva até Finalizar/Pausar. */
  private readonly examMode = signal(false);

  private lastActivity = Date.now();
  private tickRef?: ReturnType<typeof setInterval>;
  private started = false;
  private readonly activityEvents = ['click', 'keydown', 'mousemove', 'scroll', 'touchstart'];
  private readonly onActivity = () => this.markActivity();

  constructor() {
    // Liga/desliga a vigilância conforme o usuário está autenticado.
    effect(() => {
      if (this.auth.currentUser()) this.start();
      else this.stop();
    });
  }

  isExamMode(): boolean {
    return this.examMode();
  }

  /** Marca o início de um simulado — a sessão não expira até Finalizar/Pausar. */
  beginExam(): void {
    this.examMode.set(true);
    this.warning.set(false);
    this.markActivity();
  }

  /** Fim do simulado (Finalizar/Pausar/sair da tela): volta às regras normais de sessão. */
  endExam(): void {
    this.examMode.set(false);
    this.markActivity();
  }

  /** "Continuar conectado" no modal: renova o token e zera a inatividade. */
  continueSession(): void {
    this.markActivity();
    this.warning.set(false);
    this.auth.refreshToken().subscribe({ error: () => {} });
  }

  private start(): void {
    if (this.started) return;
    this.started = true;
    this.activityEvents.forEach(ev => window.addEventListener(ev, this.onActivity, { passive: true }));
    this.markActivity();
    this.tickRef = setInterval(() => this.tick(), this.TICK_MS);
  }

  private stop(): void {
    if (!this.started) return;
    this.started = false;
    this.activityEvents.forEach(ev => window.removeEventListener(ev, this.onActivity));
    clearInterval(this.tickRef);
    this.warning.set(false);
  }

  private markActivity(): void {
    this.lastActivity = Date.now();
    if (this.warning()) this.warning.set(false);
  }

  private tick(): void {
    // Sem sessão → nada a vigiar.
    if (!this.auth.getAccessToken()) {
      this.warning.set(false);
      return;
    }
    const now = Date.now();

    // Renovação silenciosa: mantém o access token válido sem esperar um 401. Durante o
    // simulado, ou com atividade recente, sempre renova quando está perto de expirar.
    const expMs = this.auth.getAccessTokenExpMs();
    if (expMs != null && expMs - now < this.REFRESH_SKEW_MS) {
      const recentlyActive = now - this.lastActivity < this.IDLE_LIMIT_MS;
      if (this.examMode() || recentlyActive) {
        this.auth.refreshToken().subscribe({ error: () => {} });
      }
    }

    // Durante o simulado a sessão nunca cai por inatividade.
    if (this.examMode()) {
      this.warning.set(false);
      return;
    }

    const idle = now - this.lastActivity;
    if (idle >= this.IDLE_LIMIT_MS) {
      this.warning.set(false);
      this.auth.logout();
      return;
    }

    const msToLogout = this.IDLE_LIMIT_MS - idle;
    if (msToLogout <= this.WARN_BEFORE_MS) {
      this.secondsLeft.set(Math.max(0, Math.round(msToLogout / 1000)));
      this.warning.set(true);
    } else if (this.warning()) {
      this.warning.set(false);
    }
  }
}
