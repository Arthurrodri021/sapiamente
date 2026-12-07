import { Injectable, signal } from '@angular/core';

export type CookieChoice = 'accepted' | 'rejected';

const STORAGE_KEY = 'cookie_consent';

/**
 * Consentimento de cookies (LGPD). Cookies essenciais (sessão, segurança, preferências) são sempre
 * permitidos; os não essenciais (anúncios/medição) só quando o usuário aceita. A escolha é persistida
 * no navegador — o banner só reaparece se ainda não houve decisão.
 */
@Injectable({ providedIn: 'root' })
export class ConsentService {

  /** Escolha atual (null = ainda não decidiu → mostra o banner). */
  readonly choice = signal<CookieChoice | null>(this.read());

  /** Já decidiu (aceitou ou rejeitou)? */
  decided(): boolean {
    return this.choice() !== null;
  }

  /** Cookies não essenciais (ex.: anúncios personalizados) liberados? */
  adsAllowed(): boolean {
    return this.choice() === 'accepted';
  }

  /** Medição de uso (eventos de navegação para a Inteligência do admin) liberada? */
  measurementAllowed(): boolean {
    return this.choice() === 'accepted';
  }

  accept(): void {
    this.persist('accepted');
  }

  reject(): void {
    this.persist('rejected');
  }

  private persist(choice: CookieChoice): void {
    this.choice.set(choice);
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ choice, at: new Date().toISOString() }));
    } catch {
      // localStorage indisponível (modo privado): mantém só em memória nesta sessão.
    }
  }

  private read(): CookieChoice | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const value = JSON.parse(raw)?.choice;
      return value === 'accepted' || value === 'rejected' ? value : null;
    } catch {
      return null;
    }
  }
}
