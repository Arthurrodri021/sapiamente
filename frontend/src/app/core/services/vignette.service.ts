import { Injectable, inject, signal } from '@angular/core';
import { AdsConfigService } from './ads-config.service';
import { UserService } from './user.service';

/** Onde a vinheta foi pedida (rótulo para métricas/ids de bloco no futuro). */
export type VignettePlacement = 'trilha' | 'simuladoStart' | 'simuladoFinish' | 'challengeStart';

export interface VignetteRequest {
  placement: VignettePlacement;
  /** true = o aluno continuou; false = saiu para o Premium (quem chamou não deve seguir o fluxo). */
  resolve: (continued: boolean) => void;
}

/**
 * Vinheta (anúncio de tela cheia ao trocar de etapa): Trilha a cada N questões, início/fim do
 * simulado e início dos desafios. `show()` devolve uma Promise que resolve quando o aluno fecha a
 * vinheta — quem chama só segue o fluxo depois (ex.: inicia o desafio, que tem relógio no servidor).
 * Resolve `false` quando o aluno sai pelo link do Premium (o fluxo de quem chamou não deve seguir).
 *
 * Resolve na hora (sem vinheta) quando o formato está desligado no admin, para Premium e para
 * visitante sem login. O componente que desenha é `<app-ad-vignette>`, montado na raiz.
 *
 * Nunca chamar durante o cronômetro do simulado nem entre as alternativas (regra de UX/AdSense).
 */
@Injectable({ providedIn: 'root' })
export class VignetteService {
  private adsConfig = inject(AdsConfigService);
  private userService = inject(UserService);

  readonly current = signal<VignetteRequest | null>(null);

  /** Só o plano gratuito logado vê vinheta (visitante e Premium não). */
  get eligible(): boolean {
    const profile = this.userService.currentProfile();
    if (!profile) return false;
    const isFree = String(profile.plan ?? 'free').toLowerCase() === 'free';
    return isFree && this.adsConfig.vignette();
  }

  show(placement: VignettePlacement): Promise<boolean> {
    if (!this.eligible || this.current()) return Promise.resolve(true);
    return new Promise<boolean>(resolve => this.current.set({ placement, resolve }));
  }

  close(continued = true): void {
    const req = this.current();
    this.current.set(null);
    req?.resolve(continued);
  }
}
